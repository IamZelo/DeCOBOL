package org.decobol.generation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import org.decobol.ir.IrResult;

/** Versioned canonical IR fingerprint, independent of record toString formatting. */
final class IrFingerprint {
    private static final ObjectMapper JSON = JsonMapper.builder()
            .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true).build();
    private IrFingerprint() {}
    static String hash(IrResult ir) {
        try {
            String canonical = "DECOBOL_IR_FINGERPRINT_V1\n" + JSON.writeValueAsString(ir);
            return GenerationEngine.sha256(canonical.getBytes(StandardCharsets.UTF_8));
        } catch (JsonProcessingException ex) { throw new IllegalStateException("Unable to fingerprint IR", ex); }
    }
}
