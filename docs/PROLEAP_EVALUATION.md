# ProLeap COBOL evaluation (2026-12-08)

## Scope and isolation

Evaluated [uwol/proleap-cobol](https://github.com/uwol/proleap-cobol) at commit `662fb743059fe4b1ee5ed91bbe2c0fe7b6a43717` and [uwol/proleap-cobol-parser](https://github.com/uwol/proleap-cobol-parser) at `d1bfe75bdd6d480f70c74c6345bcc02610ac30d3`. Checkouts, Maven 3.9.9, its repository, harnesses, generated Java and executables stayed under `/tmp`. No DeCOBOL code or production dependency changed. Fixture executions used small local test programs with timeouts; no production data or credentials were used.

## Upstream architecture

The root Maven reactor lists `proleap-cobol-commons`, `proleap-cobol-analysis`, `proleap-cobol-interpreter`, `proleap-cobol-transform`, and `proleap-cobol-app`. `proleap-cobol-api` exists as a separate Maven project and is absent from the root reactor. The modules target Java 17, so Java 21 can compile their sources, but this does not imply compatibility with DeCOBOL's Gradle dependency graph.

- **Commons:** PIC string/length and type services, value and arithmetic/relation helpers, line-format and copybook heuristics. These are useful reference implementations; storage behavior requires differential tests.
- **Analysis:** `CobolIssuesRunner` applies rule classes to an ASG and `CobolCodeXmlRunner` exports parse/ASG information to XML. The harness returned one XML document per fixture and 2, 5, 18, and 8 advisory issues for `hello`, `simple-storage`, `ast-flow`, and `complex-storage`, respectively. These issues are not verified migration-blocking diagnostics.
- **Interpreter:** `CobolInterpreterRunner` consumes an ASG `ProgramUnit` and a mutable state with storage, console, files, scopes and operation count. It uses statement handlers, not a verified external COBOL runtime.
- **Transformer:** `CobolTransformationRunner` reparses a file and applies registered rules to the ASG/parse tree, printing Java text to temporary files. Missing rules log warnings; a returned file does not mean generated Java compiles or preserves behavior. Its tests primarily compare generated text with golden Java files. Generated programs import a separate Spring-based `proleap-cobol-api` runtime.
- **App:** Micronaut/Jetty service around these modules. It is outside DeCOBOL's current scope and was not built or run.

The parser supplies the concrete ANTLR tree and ASG. Upstream XML and generated Java comments carry token line information, but inspection found no verified original-source map through COPY preprocessing. No explicit project dependency graph, control-flow graph or data-flow graph implementation was found in the four evaluated modules. ASG calls and interpreter scopes are useful local facts, not those graphs.

## Dependency and build compatibility

The root POM pins `io.github.uwol:proleap-cobol-parser:4.0.0`; DeCOBOL pins JitPack `v2.4.0`. Parser 4.0.0 was built locally from source into `/tmp/decobol-eval-m2`, because the upstream README instructs a local Maven install. It generated `io.proleap.cobol.CobolParser`; DeCOBOL's installed v2.4.0 provides `Cobol85Parser`. DeCOBOL's P1-05 adapter therefore cannot be switched to 4.0.0 without API changes and regression tests. No Gradle integration was attempted.

Maven 3.9.9 on Java 21 built parser 4.0.0 with `-DskipTests` (`BUILD SUCCESS`, 1:15). The four-module reactor then packaged and installed successfully with `-DskipTests`. A selected upstream Surefire invocation reported **Tests run: 0** despite compiling test classes; it is not evidence that the upstream tests pass. A direct Java harness was used instead.

The standalone `proleap-cobol-api` initially failed compilation: its source imports `jakarta.validation`, but its POM declares `javax.validation:validation-api:2.0.1.Final`. A **temporary, isolated** POM replacement with `jakarta.validation:jakarta.validation-api:3.0.2` built successfully. Generated Java still imports `javax.validation.constraints`, so compiling it required both APIs. This dependency inconsistency is an integration blocker.

## Fixture results

All five fixed-format DeCOBOL fixtures produced a Java file through the upstream transformer. Compilation below used the temporarily corrected API module and all declared runtime dependencies. This is more favorable than a plain `javac`, which failed even for `Hello` due to missing runtime imports and the generated temporary filename differing from its public class name.

| Fixture | GnuCOBOL 3.2.0 | Interpreter | Generated Java |
|---|---|---|---|
| `hello` | exit 0; `HELLO` | halted; `[HELLO]` | compiled; exit 0; `HELLO` |
| `simple-storage` | exit 0; no output | halted; no lines | compiled; exit 0; no output |
| `ast-flow` | exit 0; `BEGIN`, `YES` | halted; `[BEGIN, YES]` | **failed compilation**; qualified MOVE and COMPUTE output contain invalid references/expression |
| `complex-storage` | exit 0; no output | halted; no lines | compiled; exit 0; no output; storage aliasing and OCCURS behavior were not exercised |
| `unsupported-procedure` | exit 1; missing module `OTHER` | exception: file for `OTHER` not found | compiled; **exit 0**; generated `CALL` is an empty `try/catch` |

Examples from generated Java: `ast-flow` contained `result_n = item.group_a;` for `MOVE ITEM OF GROUP-A TO RESULT-N` and `result_n = result_nBigDecimal.ONE;` for `COMPUTE RESULT-N = RESULT-N + 1`. The `CALL 'OTHER'` fixture emitted an empty `try { } catch (Exception e) { }`, silently changing observable failure behavior. The transformer also logged a missing rule for `GobackStatementContext`. Its line comments use parser token line numbers; they are not verified original COPY provenance.

## Feature coverage matrix

"Observed" means only the named fixture or source path was checked. It is not general COBOL support.

| Feature | Upstream evidence | Evaluation |
|---|---|---|
| PIC, VALUE | Commons services and transformation rules; simple fixture initialized fields | Simple cases observed; no boundary/layout verification |
| COMP-3 | ASG usage enum and analysis rules | Recognition observed in source; packed storage behavior untested |
| OCCURS | Transformer rules and interpreter storage TODO/FIXME | Complex fixture generated Java, but no indexed behavior test; unverified |
| REDEFINES | Analysis rule and transformer data rule | Complex fixture generated separate fields; aliasing unverified and likely unsafe |
| MOVE | Interpreter handler; transformer rule | Qualified MOVE in `ast-flow` generated invalid Java |
| Arithmetic / IF | Handlers and transform rules | Interpreter matched `ast-flow`; generated COMPUTE did not compile |
| PERFORM | Interpreter handlers and transform rules | `ast-flow` interpreter matched oracle; generated Java compiled neither full flow nor GOBACK in that fixture |
| CALL | Handler and transform rule | Interpreter reported missing target; generated Java silently succeeded |
| COPY | Parser preprocessing and copybook heuristics | No DeCOBOL copybook fixture tested; source mapping and missing-copybook behavior unverified |
| Program dependencies | ASG call objects exist | No project graph observed or tested |
| CFG / data flow | No dedicated graph implementation found | Not available as a verified reusable capability |
| Source provenance | Token line comments, ASG contexts | Original file/column mapping after preprocessing unverified |

## Comparison with DeCOBOL P1-05

DeCOBOL already uses the MIT parser's tree and ASG through a stable local boundary, then exports immutable AST nodes, shared symbol identities, explicit resolution status, unsupported diagnostics and deterministic JSON. Upstream's XML export could inform coverage comparisons, but it is tied to parser 4.0.0 and does not replace the Decobol-owned AST contract. Upstream analysis rules may suggest checks; they are not a substitute for source-located migration blockers. The interpreter is worth keeping as an **independent experimental oracle** alongside GnuCOBOL, with mismatches recorded rather than trusted away. The transformer should not replace DeCOBOL's planned typed IR, deterministic lowering or validation gates: the fixtures exposed compile failure and behavior loss. DeCOBOL's parser adapter, provenance policy, unsupported status, AST, future dependency graph, IR and verification runner remain necessary.

## Licensing

The [parser is MIT licensed](https://github.com/uwol/proleap-cobol-parser/blob/main/LICENSE). The broader [ProLeap COBOL project is AGPL-3.0](https://github.com/uwol/proleap-cobol/blob/main/LICENSE). Keep those licenses separate. Upstream states generated source is not subject to its AGPL; the [GNU GPL FAQ](https://www.gnu.org/licenses/gpl-faq.html) explains that output generally derives its copyright status from input, though copied program material can matter. AGPL section 13 addresses source availability for modified versions used over a network; see the [license text](https://opensource.org/license/agpl-3-0). Linking, bundling, modifying or exposing upstream code as a service needs project-specific legal review before integration. This evaluation makes no compatibility or deployment determination.

## Recommended strategy and limitations

Keep DeCOBOL's production dependencies unchanged. Proceed with P1-06 on the existing parser and Decobol-owned graph model. Use upstream modules only as isolated comparative references or optional experimental tools after legal review and dedicated fixture tests. Before considering any runtime reuse, resolve parser-version compatibility, the API validation mismatch, zero-test Surefire behavior and the observed CALL/COMPUTE/MOVE failures. Generated Java's successful compilation on a trivial fixture is not proof of equivalence.

The fixture set is small, uses fixed format, and has no COPY, packed-decimal arithmetic, file I/O, CICS or DB2 execution. The transformer was not tested against a full Gradle application. No upstream code was copied into DeCOBOL.

## Commands executed and results

All paths below were isolated under `/tmp` except read-only DeCOBOL fixtures and the final DeCOBOL test command.

```text
git clone --depth 1 https://github.com/uwol/proleap-cobol.git /tmp/decobol-proleap-eval           PASS
git clone --depth 1 https://github.com/uwol/proleap-cobol-parser.git /tmp/decobol-proleap-parser-eval PASS
curl .../apache-maven-3.9.9-bin.tar.gz -o /tmp/decobol-apache-maven-3.9.9.tar.gz               PASS
/tmp/apache-maven-3.9.9/bin/mvn -Dmaven.repo.local=/tmp/decobol-eval-m2 -DskipTests install   PASS (parser 4.0.0)
mvn -q -ntp -Dmaven.repo.local=/tmp/decobol-eval-m2 -DskipTests -pl commons,analysis,interpreter,transform -am package PASS
mvn -Dtest=EvaluationFixtureTest -Dsurefire.failIfNoSpecifiedTests=false -pl transform -am test  BUILD SUCCESS; 0 tests run
mvn -f proleap-cobol-api/pom.xml -DskipTests package                                           FAIL (jakarta.validation missing)
same command after isolated POM dependency correction                                             PASS
javac generated Hello with no runtime classpath                                                  FAIL (16 errors)
javac generated fixtures with isolated runtime classpath                                         4 PASS, ast-flow FAIL
java generated Hello, Simple_storage, Complex_storage, Unsupported_procedure                    exits 0, 0, 0, 0
cobc -x on five fixtures                                                                          5 compile PASS; executions 0,0,0,0,1
direct analysis harness                                                                          XML 1 each; issues 2,5,18,8
direct interpreter harness                                                                       4 halted; missing CALL target failed
./gradlew test --no-daemon --offline (DeCOBOL)                                                   BUILD SUCCESS; 23 tests
```

The abbreviated Maven module names in the command summary stand for their full `proleap-cobol-*` names in the executed command. Direct harness sources and generated artifacts were retained under `/tmp` for inspection, not committed.
