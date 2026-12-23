package ccsim.testing;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Ties a test to the requirements it verifies, so that a reviewer can check tests against
 * requirements and the traceability report can show which requirements have no test.
 *
 * <p>Allowed identifiers (checked by the {@code traceabilityReport} Gradle task, which fails
 * the build on an unknown one):
 * <ul>
 *   <li>{@code FR-nnn} and {@code SC-nnn} from the feature spec (spec.md);
 *   <li>{@code SIM-n}, {@code AGT-n}, {@code STF-n}, {@code ORD-n} from the domain model rules;
 *   <li>{@code §8.1} and so on, the Scenario sections of the domain model.
 * </ul>
 *
 * <p>A test that checks a helper rather than a requirement uses {@code internal} with the reason
 * and names the requirement that the helper supports. Every test method needs one or the other.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD})
public @interface Covers {

    /** Identifiers of the requirements this test verifies. */
    String[] value() default {};

    /** Reason this test checks a helper and not a requirement directly; empty if it verifies requirements. */
    String internal() default "";
}
