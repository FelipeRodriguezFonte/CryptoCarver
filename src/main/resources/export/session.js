document.addEventListener("click", async (event) => {
  const button = event.target.closest("td.copy button");
  if (!button) return;
  const code = button.closest("tr").querySelector("code");
  try {
    await navigator.clipboard.writeText(code.textContent);
  } catch (refused) {
    const range = document.createRange();
    range.selectNodeContents(code);
    getSelection().removeAllRanges();
    getSelection().addRange(range);
    document.execCommand("copy");
  }
  const word = button.textContent;
  button.textContent = "✓";
  setTimeout(() => { button.textContent = word; }, 1200);
});
// What is folded on the screen is also printed.
addEventListener("beforeprint", () => document.querySelectorAll("details").forEach((details) => { details.open = true; }));
