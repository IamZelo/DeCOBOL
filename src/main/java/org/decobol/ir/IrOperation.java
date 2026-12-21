package org.decobol.ir;

import java.util.List;

public sealed interface IrOperation permits IrOperation.Display, IrOperation.StopRun, IrOperation.Unsupported {
    String id();
    IrOrigin origin();

    record Display(String id, IrOrigin origin, List<IrExpression> operands, String outputMode)
            implements IrOperation {
        public Display { operands = List.copyOf(operands); }
    }
    record StopRun(String id, IrOrigin origin) implements IrOperation {}
    /** The AST subtree remains available by origin.astNodeId; nested branches are never flattened. */
    record Unsupported(String id, IrOrigin origin, String statementKind, String reason,
                       List<String> diagnosticCodes, List<IrExpression> availableOperands) implements IrOperation {
        public Unsupported {
            diagnosticCodes = List.copyOf(diagnosticCodes);
            availableOperands = List.copyOf(availableOperands);
        }
        public Unsupported(String id, IrOrigin origin, String statementKind, String reason, List<String> diagnosticCodes) {
            this(id, origin, statementKind, reason, diagnosticCodes, List.of());
        }
    }
}
