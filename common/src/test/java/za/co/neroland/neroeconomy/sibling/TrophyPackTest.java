package za.co.neroland.neroeconomy.sibling;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** The trophies name gates and texts that exist, and the collection names trophies that exist. */
class TrophyPackTest {
    private static final String DATA = "/data/neroeconomy/";
    private static final String NAMESPACE = "neroeconomy:";

    private static JsonObject read(String path) throws IOException {
        try (InputStream in = TrophyPackTest.class.getResourceAsStream(path)) {
            assertTrue(in != null, "missing " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    /** Every text and gate a file names, however deep. */
    private static void check(JsonElement element, JsonObject lang) throws IOException {
        if (element.isJsonArray()) {
            for (JsonElement one : element.getAsJsonArray()) check(one, lang);
        } else if (element.isJsonObject()) {
            for (var entry : element.getAsJsonObject().entrySet()) {
                JsonElement value = entry.getValue();
                if ("gate".equals(entry.getKey())) {
                    read(DATA + "neroland_gates/" + value.getAsString().substring(NAMESPACE.length()) + ".json");
                } else if (value.isJsonPrimitive() && value.getAsString().contains(".neroeconomy.")) {
                    assertTrue(lang.has(value.getAsString()), value.getAsString());
                } else {
                    check(value, lang);
                }
            }
        }
    }

    @Test void everythingATrophyNamesExists() throws IOException {
        JsonObject lang = read("/assets/neroeconomy/lang/en_us.json");
        JsonObject collection = read(DATA + "neroland_trophy_collections/good_company.json");
        check(collection, lang);
        var members = collection.getAsJsonArray("members");
        assertFalse(members.isEmpty());
        for (JsonElement member : members) {
            check(read(DATA + "neroland_trophies/" + member.getAsString().substring(NAMESPACE.length()) + ".json"), lang);
        }
    }
}
