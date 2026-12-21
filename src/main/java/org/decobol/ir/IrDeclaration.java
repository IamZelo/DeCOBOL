package org.decobol.ir;

import java.util.List;

public record IrDeclaration(String id, String programId, String symbolId, String name, int level, int order,
                            String parentSymbolId, IrType type, IrInitialization initialization,
                            String rawPicture, String rawValue, String usage, IrOrigin origin,
                            List<String> diagnosticCodes) {
    public IrDeclaration { diagnosticCodes = List.copyOf(diagnosticCodes); }
}
