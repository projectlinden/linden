package io.github.projectlinden.keycloak.code;

/**
 * The answer to "is this the code?" – and the code as it is afterwards (keep that one, drop the old).
 */
public record CodeCheck(Result result, IssuedCode code) {

    public enum Result {
        CORRECT,
        WRONG,
        /**
         * The fifth wrong try – or any try after it. The code is dead; only a new one helps.
         */
        USED_UP,
        EXPIRED
    }
}
