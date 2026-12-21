package org.decobol.ir;

public sealed interface IrInitialization permits IrInitialization.ExplicitLiteral, IrInitialization.Absent,
        IrInitialization.Unsupported, IrInitialization.Unresolved {
    record ExplicitLiteral(IrExpression literal) implements IrInitialization {}
    record Absent() implements IrInitialization {}
    record Unsupported(String reason) implements IrInitialization {}
    record Unresolved(String reason) implements IrInitialization {}
}
