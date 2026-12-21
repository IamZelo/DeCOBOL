package org.decobol.ir;

import java.util.List;

/** Semantic categories; no Java storage or encoding assumptions. */
public sealed interface IrType permits IrType.Alphanumeric, IrType.Decimal, IrType.Group, IrType.Unsupported {
    record Alphanumeric(int width, String usage) implements IrType {}
    record Decimal(int precision, int scale, boolean signed, String usage) implements IrType {}
    record Group(String groupIdentity, List<String> memberIdentities) implements IrType {
        public Group { memberIdentities = List.copyOf(memberIdentities); }
    }
    record Unsupported(List<String> reasons, String inheritedFrom) implements IrType {
        public Unsupported { reasons = List.copyOf(reasons); }
    }
}
