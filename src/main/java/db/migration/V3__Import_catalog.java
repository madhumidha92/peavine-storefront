package db.migration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.zip.CRC32;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.core.io.ClassPathResource;

/** Frozen V3 resources. The original names are used only to bind the initial manifest to slugs. */
public class V3__Import_catalog extends BaseJavaMigration {
    private static final String SEED = "static/catalog.json";
    private static final String PHOTOS = "static/catalog-photos.json";
    private static final String IMPORT = "db/import/v3.sql";

    private byte[] bytes(String path) throws IOException {
        try (var in = new ClassPathResource(path).getInputStream()) {
            return in.readAllBytes();
        }
    }

    @Override public Integer getChecksum() {
        try {
            var crc = new CRC32();
            for (var path : new String[]{SEED, PHOTOS, IMPORT}) crc.update(bytes(path));
            return (int) crc.getValue();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override public void migrate(Context context) throws Exception {
        var mapper = new ObjectMapper();
        var seed = mapper.readTree(bytes(SEED));
        var photos = mapper.readTree(bytes(PHOTOS));
        var bySlug = mapper.createObjectNode();
        var digest = MessageDigest.getInstance("SHA-256");
        for (var row : seed) {
            var photo = (ObjectNode) photos.get(row.required("name").asText());
            if (photo == null) continue;
            var file = photo.required("file").asText();
            if (!file.matches("[a-z0-9-]+\\.webp")) throw new IllegalStateException("Invalid V3 photo");
            photo.put("hash", HexFormat.of().formatHex(digest.digest(bytes("static/photos/" + file))));
            bySlug.set(row.required("slug").asText(), photo);
        }
        if (seed.size()!=343 || bySlug.size()!=53 || photos.size()!=bySlug.size())
            throw new IllegalStateException("V3 manifest mismatch");
        var connection = context.getConnection();
        try (var sql = connection.createStatement()) {
            sql.execute("create temporary table v3_inputs(seed jsonb, photos jsonb) on commit drop");
            try (var insert = connection.prepareStatement("insert into v3_inputs values (?::jsonb,?::jsonb)")) {
                insert.setString(1, seed.toString());
                insert.setString(2, bySlug.toString());
                insert.executeUpdate();
            }
            sql.execute(new String(bytes(IMPORT), StandardCharsets.UTF_8));
        }
    }
}
