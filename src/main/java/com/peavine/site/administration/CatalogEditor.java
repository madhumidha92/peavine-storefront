package com.peavine.site.administration;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.peavine.site.audit.Audit;
import com.peavine.site.authorization.Access;
import com.peavine.site.authorization.Access.Role;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.peavine.site.audit.Audit.Event.*;

@Service
public class CatalogEditor {
    private final JdbcTemplate db;
    private final Access access;
    private final StaffMutation mutation;
    private final Audit audit;

    CatalogEditor(JdbcTemplate db, Access access, StaffMutation mutation, Audit audit) {
        this.db=db;
        this.access=access;
        this.mutation=mutation;
        this.audit=audit;
    }

    public record Content(String style, String description, String title, String metaDescription) {
        Content validated() {
            return new Content(plain(style,100),plain(description,1200),plain(title,100),plain(metaDescription,240));
        }

        private static String plain(String value,int max) {
            if (value==null || value.length()>max || value.codePoints().anyMatch(c ->
                c=='<' || c=='>' || Character.isISOControl(c) || Character.getType(c)==Character.SURROGATE))
                throw new IllegalArgumentException();
            return value.isBlank() ? "" : value.strip();
        }
    }

    public record Scope(UUID store, String code, long version, boolean visible) {}
    public record Revision(@JsonProperty(required=true) long product,
                           @JsonProperty(required=true) long listing,
                           @JsonProperty(required=true) long seo) {}
    public record State(Revision revision, Content content, List<Scope> sharedStores, boolean visible,
                        boolean canHide, boolean canPublish) {}
    public record Change(UUID store, UUID product, Revision revision, List<Scope> sharedStores,
                         Content content, Boolean visible, String confirmation) {
        @Override public String toString() { return "[private]"; }
    }

    // Return the full impact only when the actor owns every listing, including hidden ones.
    private List<Scope> sharedStores(UUID actor, UUID product) {
        return db.query("""
            select l.store_id,s.store_code,l.version,l.visible
            from storefront.store_product_listings l join storefront.stores s on s.id=l.store_id
            where l.product_id=? and not exists (
                select from storefront.store_product_listings affected
                where affected.product_id=l.product_id and not exists (
                    select from storefront.admin_store_roles r join storefront.stores t on t.id=r.store_id
                    where r.store_id=affected.store_id and r.user_id=? and r.enabled and r.role='OWNER' and t.active))
            order by l.store_id
            """,(r,n)->new Scope(r.getObject(1,UUID.class),r.getString(2),r.getLong(3),r.getBoolean(4)),
            product,actor);
    }

    State state(UUID actor, UUID store, UUID product, Role role, boolean lock) {
        // Only established public departments are eligible for publication in this phase.
        var rows=db.query("""
            select p.version,l.version,coalesce(e.version,-1),coalesce(p.style,''),coalesce(p.description,''),
                   coalesce(e.title,''),coalesce(e.meta_description,''),l.visible,
                   p.active and not l.restricted and not l.allocated and l.carried is not false
                   and coalesce(l.minimum_age,21)<=21 and exists (
                       select from storefront.product_categories pc join storefront.categories c on c.id=pc.category_id
                       where pc.product_id=p.id and pc.is_primary and c.active and c.slug in
                       ('beer','brandy-cognac','craft-beer','gin','hard-cider-sake','liqueurs-aperitifs',
                        'mixers-bar','nonalcoholic','premixed-cocktails','ready-to-drink','rum',
                        'tequila-mezcal','vodka','whiskey','wine'))
                   and not exists (
                       select from storefront.store_product_listings other join storefront.products item
                       on item.id=other.product_id where other.store_id=l.store_id and other.visible
                       and item.id<>p.id and lower(trim(item.name))=lower(trim(p.name)))
            from storefront.store_product_listings l join storefront.products p on p.id=l.product_id
            left join storefront.product_seo e on e.product_id=p.id
            where l.store_id=? and p.id=?
            """+(lock?" for update of p,l":""),(r,n)->new State(
                new Revision(r.getLong(1),r.getLong(2),r.getLong(3)),
                new Content(r.getString(4),r.getString(5),r.getString(6),r.getString(7)),
                List.of(),r.getBoolean(8),r.getBoolean(8) && (role==Role.OWNER || role==Role.MANAGER),
                !r.getBoolean(8) && role==Role.OWNER && r.getBoolean(9)),store,product);
        if (rows.isEmpty()) throw new AccessDeniedException("Outside catalog");
        var row=rows.getFirst();
        if (role!=Role.OWNER) return row;
        return new State(row.revision(),row.content(),sharedStores(actor,product),
            row.visible(),row.canHide(),row.canPublish());
    }

    @Transactional(timeout=8,noRollbackFor=StaffMutation.IncorrectPassword.class)
    public void save(UUID actor, Change change, HttpServletRequest request) {
        if (change.store()==null || change.product()==null || change.revision()==null ||
            (change.content()==null)==(change.visible()==null)) throw new IllegalArgumentException();
        mutation.begin(request,actor);
        Role role=access.require(actor,change.store(),Role.OWNER,Role.MANAGER);
        boolean editing=change.content()!=null;
        if (role!=Role.OWNER && (editing || Boolean.TRUE.equals(change.visible()))) throw new AccessDeniedException("Owner required");
        State current=state(actor,change.store(),change.product(),role,true);
        if (editing && current.sharedStores().isEmpty()) throw new AccessDeniedException("Insufficient scope");
        if (!current.revision().equals(change.revision()) ||
            (editing && !current.sharedStores().equals(change.sharedStores()))) throw conflict();
        if (editing) {
            Content next=change.content().validated();
            if (current.content().equals(next)) throw new IllegalArgumentException();
            mutation.confirm(actor,change.store(),change.confirmation());
            updateContent(actor,change,current,next);
        } else {
            if (change.sharedStores()!=null || !(change.visible()?current.canPublish():current.canHide()))
                throw new IllegalArgumentException();
            mutation.confirm(actor,change.store(),change.confirmation());
            int count=db.update("""
                update storefront.store_product_listings set visible=?
                where store_id=? and product_id=? and version=?
                """,change.visible(),change.store(),change.product(),current.revision().listing());
            if (count!=1) throw conflict();
            audit.write(actor,change.store(),change.visible()?LISTING_PUBLISHED:LISTING_HIDDEN,
                change.product(),true,current.visible()?"VISIBLE":"HIDDEN",change.visible()?"VISIBLE":"HIDDEN");
        }
    }

    private void updateContent(UUID actor, Change change, State current, Content next) {
        Content before=current.content();
        var fields=new ArrayList<String>();
        if (!before.style().equals(next.style())) fields.add("STYLE");
        if (!before.description().equals(next.description())) fields.add("DESCRIPTION");
        if (!before.title().equals(next.title())) fields.add("TITLE");
        if (!before.metaDescription().equals(next.metaDescription())) fields.add("META_DESCRIPTION");
        long version=current.revision().product();
        // The master revision also advances for metadata-only changes.
        int count=db.update("""
            update storefront.products set style=nullif(?,''),description=nullif(?,'')
            where id=? and version=?
            """,next.style(),next.description(),change.product(),version);
        if (count!=1) throw conflict();
        if (!before.title().equals(next.title()) || !before.metaDescription().equals(next.metaDescription())) {
            long seo=current.revision().seo();
            count=seo<0 ? db.update("""
                insert into storefront.product_seo(product_id,title,meta_description)
                values(?,nullif(?,''),nullif(?,'')) on conflict do nothing
                """,change.product(),next.title(),next.metaDescription()) :
                db.update("""
                update storefront.product_seo set title=nullif(?,''),meta_description=nullif(?,'')
                where product_id=? and version=?
                """,next.title(),next.metaDescription(),change.product(),seo);
            if (count!=1) throw conflict();
        }
        for (Scope scope:current.sharedStores()) {
            audit.write(actor,scope.store(),PRODUCT_EDITED,change.product(),true,
                "v"+version,"v"+(version+1)+" "+String.join(", ",fields));
        }
    }

    private ResponseStatusException conflict() { return new ResponseStatusException(HttpStatus.CONFLICT); }
}
