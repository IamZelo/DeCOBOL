package org.decobol.verification;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** One reproducible, trusted-local-fixture comparison. */
public record VerificationRequest(String caseId, String referenceProfile, ComparisonPolicy comparisonPolicy,
        Path cobolSource, List<Path> javaSources, String mainClass,
        byte[] stdin, List<String> arguments, List<Path> copybookDirectories, Map<String, String> environment,
        Duration compilationTimeout, Duration executionTimeout, int outputLimit, Path cobc, Path javac, Path java,
        boolean retainArtifacts) {
    public static final String PROFILE = "GNUCOBOL_3_2_DEFAULT_FIXED";
    public enum ComparisonPolicy { EXACT_STDOUT_STDERR_EXIT_BYTES }
    public VerificationRequest {
        Objects.requireNonNull(caseId); Objects.requireNonNull(cobolSource); Objects.requireNonNull(mainClass);
        Objects.requireNonNull(comparisonPolicy);
        if (!PROFILE.equals(referenceProfile)) throw new IllegalArgumentException("Unsupported reference profile: " + referenceProfile);
        if (caseId.isBlank() || mainClass.isBlank() || outputLimit < 1) throw new IllegalArgumentException("Invalid verification request");
        javaSources = List.copyOf(javaSources); arguments = List.copyOf(arguments);
        copybookDirectories = List.copyOf(copybookDirectories); environment = Map.copyOf(environment);
        stdin = stdin.clone();
        if (javaSources.isEmpty() || compilationTimeout.isNegative() || compilationTimeout.isZero()
                || executionTimeout.isNegative() || executionTimeout.isZero()) throw new IllegalArgumentException("Invalid verification request");
    }
    @Override public byte[] stdin() { return stdin.clone(); }
    public VerificationRequest(String caseId, String referenceProfile, Path cobolSource, List<Path> javaSources, String mainClass,
            byte[] stdin, List<String> arguments, List<Path> copybookDirectories, Map<String, String> environment,
            Duration compilationTimeout, Duration executionTimeout, int outputLimit, Path cobc, Path javac, Path java,
            boolean retainArtifacts) {
        this(caseId, referenceProfile, ComparisonPolicy.EXACT_STDOUT_STDERR_EXIT_BYTES, cobolSource, javaSources,
                mainClass, stdin, arguments, copybookDirectories, environment, compilationTimeout,
                executionTimeout, outputLimit, cobc, javac, java, retainArtifacts);
    }
    public VerificationRequest(String caseId, Path cobolSource, List<Path> javaSources, String mainClass,
            byte[] stdin, List<String> arguments, List<Path> copybookDirectories, Map<String, String> environment,
            Duration compilationTimeout, Duration executionTimeout, int outputLimit, Path cobc, Path javac, Path java,
            boolean retainArtifacts) {
        this(caseId, PROFILE, ComparisonPolicy.EXACT_STDOUT_STDERR_EXIT_BYTES, cobolSource, javaSources, mainClass, stdin, arguments, copybookDirectories,
                environment, compilationTimeout, executionTimeout, outputLimit, cobc, javac, java, retainArtifacts);
    }
    public static VerificationRequest defaults(String id, Path cobol, List<Path> javaSources, String mainClass) {
        return new VerificationRequest(id, cobol, javaSources, mainClass, new byte[0], List.of(), List.of(),
                Map.of(), Duration.ofSeconds(20), Duration.ofSeconds(5), 1_048_576,
                Path.of("cobc"), Path.of("javac"), Path.of("java"), false);
    }
}
