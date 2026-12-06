import js from '@eslint/js';
import { defineConfig, globalIgnores } from 'eslint/config';
import tseslint from 'typescript-eslint';
import reactHooks from 'eslint-plugin-react-hooks';
import prettier from 'eslint-config-prettier';

export default defineConfig([
  globalIgnores(['**/dist/', '**/dist-fake-lock/', '**/node_modules/']),

  js.configs.recommended,
  tseslint.configs.strictTypeChecked,
  {
    languageOptions: {
      parserOptions: {
        project: ['./linden-web/tsconfig.app.json', './linden-web/tsconfig.node.json', './linden-crypto/tsconfig.json'],
        tsconfigRootDir: import.meta.dirname,
      },
    },
  },

  {
    plugins: { 'react-hooks': reactHooks },
    rules: {
      'react-hooks/rules-of-hooks': 'error',
      'react-hooks/exhaustive-deps': 'error',
    },
  },

  {
    rules: {
      // Never render HTML from a string – the way foreign script gets into a page (ADR-0011, ENGINEERING § 1).
      'no-restricted-syntax': [
        'error',
        {
          selector: "JSXAttribute[name.name='dangerouslySetInnerHTML']",
          message: 'Never render HTML from a string – it is how foreign script gets into the page (ADR-0011).',
        },
      ],
      // No code from strings – the strict CSP forbids it in the browser anyway.
      'no-eval': 'error',
      'no-new-func': 'error',
      // No stray console.log – a token or a profile must never end up in the console (SEC-007).
      'no-console': ['error', { allow: ['warn', 'error'] }],
    },
  },

  // This config file itself is plain JavaScript, outside every tsconfig – no type-based rules for it.
  { files: ['**/*.js'], extends: [tseslint.configs.disableTypeChecked] },

  prettier,
]);
