package org.decobol.ir;

import org.decobol.parser.SourceSpan;

/** A null span means coordinates are unavailable. Existing spans remain unverified. */
public record IrOrigin(String source, String programId, String astNodeId, String symbolId,
                       SourceSpan span, boolean synthetic) {}
