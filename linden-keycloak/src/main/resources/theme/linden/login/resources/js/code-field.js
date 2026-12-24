/*
 * The code field on the email-code page (UX-003 item 2): keeps the digits only, so a code copied from the email as
 * "827 163" – with its space, often with one more in front – still sits one digit per box.
 *
 * An extra, not a must: with scripts off the field still works, because the server ignores the spaces too.
 * It only tidies the field – it never submits the form and never sends anything anywhere (UX-003 item 4).
 */
(function () {
  "use strict";

  var CODE_LENGTH = 6;
  var field = document.getElementById("code");
  if (!field) {
    return;
  }

  function keepDigitsOnly() {
    var digits = field.value.replace(/\D/g, "").slice(0, CODE_LENGTH);
    if (digits !== field.value) {
      field.value = digits;
    }
  }

  field.addEventListener("input", keepDigitsOnly);
  keepDigitsOnly(); // a value the browser put back, e.g. after Back
})();
