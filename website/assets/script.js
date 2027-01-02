/* A table that is wider than the screen can also be moved with the keyboard. */
const tables = new ResizeObserver(entries => {
  for (const { target } of entries) {
    const attributes = { tabindex: "0", role: "region", "aria-label": "Table" };
    for (const [name, value] of Object.entries(attributes)) {
      if (target.scrollWidth > target.clientWidth) target.setAttribute(name, value);
      else target.removeAttribute(name);
    }
  }
});
document$.subscribe(() => {
  for (const table of document.querySelectorAll(".md-typeset__scrollwrap")) tables.observe(table);
});
