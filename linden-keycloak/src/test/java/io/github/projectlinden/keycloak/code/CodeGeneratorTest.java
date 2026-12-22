package io.github.projectlinden.keycloak.code;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CodeGeneratorTest {

    @Test
    void newCode_isAlwaysExactlySixDigits() {
        CodeGenerator generator = new CodeGenerator();

        for (int i = 0; i < 10_000; i++) {
            assertThat(generator.newCode()).matches("\\d{6}");
        }
    }

    @Test
    void newCode_keepsLeadingZeros() {
        // A random source that always answers 42 – the code must still be six digits, not "42".
        SecureRandom alwaysFortyTwo = new SecureRandom() {
            @Override
            public int nextInt(int bound) {
                return 42;
            }
        };

        assertThat(new CodeGenerator(alwaysFortyTwo).newCode()).isEqualTo("000042");
    }

    @Test
    void newCode_isNotTheSameEveryTime() {
        CodeGenerator generator = new CodeGenerator();
        Set<String> codes = new HashSet<>();

        for (int i = 0; i < 100; i++) {
            codes.add(generator.newCode());
        }

        // 100 codes from a million: practically never more than a couple of repeats.
        assertThat(codes).hasSizeGreaterThan(95);
    }
}
