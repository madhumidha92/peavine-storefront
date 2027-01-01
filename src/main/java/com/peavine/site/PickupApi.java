package com.peavine.site;
import com.peavine.site.catalog.service.ProductCatalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/pickup")
class PickupApi {
    private static final Logger LOG = LoggerFactory.getLogger(PickupApi.class);
    private static final int MAX_BODY = 12_000;
    private static final String ERR = "We couldn’t confirm receipt. Please try again or call (775) 357-9631.";
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@<>,;:]+@[^\\s@<>,;:]+\\.[^\\s@<>,;:]+$");
    private static final Pattern ID = Pattern.compile("(?i)^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$");
    private final SiteSettings site;
    private final PickupSettings setup;
    private final UpstreamClient upstream;
    private final ObjectMapper mapper;
    private final ProductCatalog catalog;
    private final Map<String, Long> smsAttempted = new ConcurrentHashMap<>();

    PickupApi(SiteSettings site, PickupSettings setup, UpstreamClient upstream, ObjectMapper mapper, ProductCatalog catalog) throws IOException {
        this.site=site; this.setup=setup; this.upstream=upstream; this.mapper=mapper;
        this.catalog=catalog;
    }

    @GetMapping("/settings") Map<String,Object> config() {
        boolean enabled=setup.ready(site);
        return Map.of("enabled", enabled, "siteKey", enabled ? site.turnstileSiteKey() : "");
    }

    @PostMapping(consumes="application/json") ResponseEntity<Map<String,Object>> place(HttpServletRequest request) {
        if(!setup.ready(site))return error(503,"Online pickup requests aren’t enabled yet. Please call (775) 357-9631.");
        if(!site.publicOrigin().equals(request.getHeader("Origin")))return error(403,"Please use the Peavine website.");
        var data=body(request);
        var pickup=validate(data);
        if(pickup==null)return error(400,"Check your contact information, age confirmation and pickup list.");
        var token=value(data,"token",2048);
        if(token.isEmpty())return error(400,"Complete the security check and try again.");
        try {
            if(!upstream.verify(token,"pickup"))return error(403,"The security check didn’t pass. Please try again.");
            upstream.sendPickupEmail(pickup.name(),pickup.phone(),pickup.email(),pickup.id(),pickup.reference(),pickup.lines());
        } catch(IOException e) {
            return error(502,ERR);
        } catch(InterruptedException e) {
            Thread.currentThread().interrupt();return error(503,ERR);
        }
        // The store inbox is the durable record. Never reject an accepted request just because the SMS failed.
        if(firstAlertAttempt(pickup.id())) {
            try { upstream.sendPickupAlert(setup,pickup.reference()); }
            catch(IOException e) { LOG.warn("Pickup SMS not accepted: {}",pickup.reference()); }
            catch(InterruptedException e) { Thread.currentThread().interrupt();LOG.warn("Pickup SMS status unknown: {}",pickup.reference()); }
        }
        return ResponseEntity.ok(Map.of("ok",true,"reference",pickup.reference()));
    }

    private synchronized boolean firstAlertAttempt(String id) {
        long now=System.currentTimeMillis();
        if(smsAttempted.size()>=500)smsAttempted.entrySet().removeIf(e->now-e.getValue()>Duration.ofHours(24).toMillis());
        if(smsAttempted.size()>=1000){
            var keys=smsAttempted.keySet().iterator();
            if(keys.hasNext())smsAttempted.remove(keys.next());
        }
        return smsAttempted.putIfAbsent(id,now)==null;
    }

    private JsonNode body(HttpServletRequest r) {
        try {
            if(r.getContentLengthLong()>MAX_BODY)return null;
            var bytes=r.getInputStream().readNBytes(MAX_BODY+1);
            if(bytes.length>MAX_BODY)return null;
            var data=mapper.readTree(bytes);return data!=null&&data.isObject()?data:null;
        } catch(IOException e) {return null;}
    }
    private Pickup validate(JsonNode data) {
        if(data==null||!data.path("adult").isBoolean()||!data.path("adult").asBoolean())return null;
        var lines=data.path("items");
        if(!lines.isArray()||lines.isEmpty()||lines.size()>12)return null;
        String name=value(data,"name",80),email=value(data,"email",180),id=value(data,"requestId",36).toLowerCase(Locale.ROOT);
        String rawPhone=value(data,"phone",30);
        if(!rawPhone.matches("\\+?[0-9 ().-]+"))return null;
        String phone=rawPhone.replaceAll("\\D","").replaceFirst("^1(?=\\d{10}$)","");
        if(name.isEmpty()||name.chars().anyMatch(Character::isISOControl)||!EMAIL.matcher(email).matches()
            ||!phone.matches("[2-9]\\d{9}")||!ID.matcher(id).matches())return null;
        var seen=new HashSet<String>();
        var picked=new ArrayList<String>();int count=0;
        for(var line:lines) {
            var item=value(line,"name",260);
            var qty=line.path("quantity");
            if(item.isEmpty()||!seen.add(item)||!qty.isIntegralNumber()
                ||!qty.canConvertToInt()||qty.asInt()<1||qty.asInt()>12)return null;
            count+=qty.asInt();picked.add(qty.asInt()+" x "+item);
        }
        if(count>24||!catalog.containsAll(seen))return null;
        return new Pickup(name,"+1"+phone,email,id,"P-"+id.replace("-","").substring(0,12).toUpperCase(Locale.ROOT),List.copyOf(picked));
    }
    private static String value(JsonNode data,String key,int max) {
        var n=data.path(key);if(!n.isTextual())return "";
        var s=n.asText().strip();return s.length()<=max?s:"";
    }
    private static ResponseEntity<Map<String,Object>> error(int status,String reason) {
        return ResponseEntity.status(status).body(Map.of("error",reason));
    }
    private record Pickup(String name,String phone,String email,String id,String reference,List<String> lines){}
}
