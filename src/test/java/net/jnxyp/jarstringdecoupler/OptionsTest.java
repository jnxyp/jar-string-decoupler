package net.jnxyp.jarstringdecoupler;

import net.jnxyp.jarstringdecoupler.cli.Mode;
import net.jnxyp.jarstringdecoupler.cli.Options;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OptionsTest {
    @Test
    void defaultsPreferRecommendedFullDecoupling() {
        Options options = parse("--input", "in.jar", "--output", "out.jar");

        assertEquals(Mode.LDC_SITES, options.mode());
        assertTrue(options.verify());
        assertTrue(options.failOnConstantPoolOverflow());
        assertTrue(options.failOnUnsupportedAttribute());
        assertFalse(options.dryRun());
    }

    @Test
    void booleanFlagsCanBeBareTrueOrFalse() {
        Options bare = parse("--input", "in.jar", "--output", "out.jar", "--dry-run");
        Options explicitTrue = parse("--input", "in.jar", "--output", "out.jar", "--dry-run", "true");
        Options explicitFalse = parse("--input", "in.jar", "--output", "out.jar", "--verify", "false",
                "--fail-on-constant-pool-overflow", "false", "--fail-on-unsupported-attribute", "false");

        assertTrue(bare.dryRun());
        assertTrue(explicitTrue.dryRun());
        assertFalse(explicitFalse.verify());
        assertFalse(explicitFalse.failOnConstantPoolOverflow());
        assertFalse(explicitFalse.failOnUnsupportedAttribute());
    }

    @Test
    void singleDashLongFlagsAreRejected() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> parse("-verify", "false", "--input", "in.jar", "--output", "out.jar"));

        assertTrue(exception.getMessage().contains("unexpected argument"));
    }

    private Options parse(String... args) {
        return Options.parse(args);
    }
}
