package org.decobol.ir;

import java.math.BigDecimal;

public sealed interface IrExpression permits IrExpression.NumericLiteral, IrExpression.TextLiteral,
        IrExpression.SymbolRead, IrExpression.Unresolved, IrExpression.Unsupported {
    String id();
    IrOrigin origin();
    IrType type();

    record NumericLiteral(String id, IrOrigin origin, IrType.Decimal type, BigDecimal value,
                          String lexeme) implements IrExpression {}
    record TextLiteral(String id, IrOrigin origin, IrType.Alphanumeric type, String value,
                       String lexeme) implements IrExpression {}
    record SymbolRead(String id, IrOrigin origin, IrType type, String symbolId) implements IrExpression {}
    record Unresolved(String id, IrOrigin origin, IrType.Unsupported type, String expression,
                      String reason) implements IrExpression {}
    record Unsupported(String id, IrOrigin origin, IrType.Unsupported type, String expression,
                       String reason) implements IrExpression {}
}
