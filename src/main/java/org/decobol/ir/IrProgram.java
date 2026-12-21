package org.decobol.ir;

import java.util.List;

public record IrProgram(String id, String name, IrOrigin origin, List<String> declarationIds,
                        List<IrOperation> operations) {
    public IrProgram { declarationIds = List.copyOf(declarationIds); operations = List.copyOf(operations); }
}
