"""Opens every page in a browser, and looks for what a program can find (R15).

Playwright comes from accessibility.txt. The browser is one that is already installed.
"""

import asyncio
import os
import shutil
import sys
from dataclasses import dataclass
from pathlib import Path

from documents import PATH, Unusable, clean

NAMES = ("chromium", "chromium-browser", "google-chrome", "google-chrome-stable", "chrome")
# Where the installers of other systems put them, because no command leads there.
PLACES = (
    "/Applications/Chromium.app/Contents/MacOS/Chromium",
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
    r"C:\Program Files\Google\Chrome\Application\chrome.exe",
    r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
)
THEMES = ("light", "dark")
NARROW = 360
WIDTHS = (NARROW, 1280)
# An address that does not exist, for the page 404.html.
UNKNOWN = "no/such/page/"
RULES = ("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa")
AT_ONCE = 6
TIME_LIMIT = 15_000

AXE = """rules => axe.run({runOnly: rules}).then(
  result => result.violations.flatMap(
    one => one.nodes.map(node => [one.id, node.target.join(" ")])))"""
STORED = "() => [...Object.keys(localStorage), ...Object.keys(sessionStorage)]"
OVERFLOW = "() => document.documentElement.scrollWidth - window.innerWidth"
LOGOS = """() => [["header", ".md-header .md-logo img"], ["menu", ".md-nav--primary .md-logo img"]]
  .map(([place, images]) => [place, [...document.querySelectorAll(images)]
    .filter(image => image.checkVisibility() && image.naturalWidth).length])"""
IN_VIEW = """() => {
  const place = document.querySelector(".md-sidebar--primary").getBoundingClientRect();
  return place.left >= 0 && place.width > 0;
}"""


@dataclass(frozen=True)
class View:
    page: str
    theme: str
    width: int

    def __str__(self):
        return f"{self.page or 'home page'} ({self.theme}, {self.width} pixels)"


def browser(named):
    """The program to start. Nothing is downloaded, because nobody compares its checksum."""
    if named:
        if not Path(named).is_file():
            raise Unusable(f"{named} does not exist.")
        return str(named)
    for found in (*map(shutil.which, NAMES), *PLACES):
        if found and Path(found).is_file():
            return str(found)
    raise Unusable("Chromium and Chrome are not installed. Install one of them, or name one with "
                   "--browser.")


def views(files):
    """Every page of a finished site in both themes and with both widths."""
    names = sorted(file.relative_to(files).as_posix() for file in files.rglob("*.html"))
    pages = [UNKNOWN if name == "404.html" else name.removesuffix("index.html") for name in names]
    return [View(page, theme, width) for page in pages for theme in THEMES for width in WIDTHS]


def findings(view, result):
    """One line for each thing that is wrong in a view."""
    lines = [f"{rule}: {place}" for rule, place in result["violations"]]
    lines += [f"the page sets the cookie {name}" for name in result["cookies"]]
    lines += [f"the page loads {address}" for address in result["others"]]
    lines += [f"the browser refuses something: {text}" for text in result["refused"]]
    lines += [f"the browser keeps {name}, which the note about privacy does not name"
              for name in result["stored"] if not name.endswith(".__palette")]
    if result["overflow"] > 0:
        lines.append(f"the page is {result['overflow']} pixels wider than the window")
    lines += [f"the {place} shows {number} logos in place of one"
              for place, number in result["logos"] if number != 1]
    return [f"{view}: {clean(line)}" for line in lines]


def check(files, address, program, axe, packages):
    """Opens every page below `address`, and returns what is wrong and the number of views."""
    sys.path.insert(0, str(packages))
    # Playwright would otherwise look for browsers of its own.
    os.environ["PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD"] = "1"
    from playwright.async_api import Error, async_playwright

    async def one(chromium, view, free):
        async with free:
            try:
                return findings(view, await look(chromium, view, address, axe))
            except Error as error:
                return [f"{view}: the check could not end: {clean(error.message)}"]

    async def every():
        async with async_playwright() as playwright:
            chromium = await playwright.chromium.launch(executable_path=program)
            free = asyncio.Semaphore(AT_ONCE)
            found = await asyncio.gather(*(one(chromium, view, free) for view in views(files)))
            try:
                return found, await trials(chromium, address, diagram)
            except Error as error:
                return found, [f"the trials could not end: {clean(error.message)}"]

    diagram = next((file.parent.relative_to(files).as_posix() + "/"
                    for file in sorted(files.rglob("index.html"))
                    if "assets/mermaid.min.js" in file.read_text(encoding="utf-8")), None)
    results, problems = asyncio.run(every())
    return [line for lines in results for line in lines] + problems, len(results)


async def trials(chromium, address, diagram):
    """What the policy has to stop, and what has to work with it (R6)."""
    problems = []
    host = address.removesuffix(PATH)
    context = await chromium.new_context(viewport={"width": 1280, "height": 900})
    context.set_default_timeout(TIME_LIMIT)

    async def page_with(change=None, blocked=None):
        """A new page, and the addresses outside of the site that it has asked for."""
        page = await context.new_page()
        asked = []

        async def answer(route):
            url = route.request.url
            if blocked and url.endswith(blocked):
                await route.abort()
            elif not url.startswith((address, "data:", "blob:")):
                asked.append(url)
                await route.fulfill(content_type="text/javascript", body="window.foreign = true")
            elif change and route.request.resource_type == "document":
                response = await route.fetch()
                await route.fulfill(response=response, body=change(await response.text()))
            else:
                await route.continue_()
        await page.route("**/*", answer)
        return page, asked

    # FC-36: a script of another project on the same host.
    script = f'<script src="{host}/other-project/x.js"></script></body>'
    for protected in (True, False):
        def change(text, protected=protected):
            text = text.replace("</body>", script)
            return text if protected else text.replace("Content-Security-Policy", "x-nothing")
        page, _ = await page_with(change)
        await page.goto(address, wait_until="networkidle")
        if await page.evaluate("() => window.foreign === true") is protected:
            problems.append("the browser runs the script of another project on the same host"
                            if protected else "the trial without the policy shows nothing")
        await page.close()

    if diagram:
        # Without our file, the theme asks another server for Mermaid.
        page, asked = await page_with(blocked="assets/mermaid.min.js")
        await page.goto(address + diagram, wait_until="networkidle")
        await page.wait_for_timeout(500)
        problems += [f"without our own file, the page loads {one}" for one in asked]
        await page.close()
        page, _ = await page_with()
        await page.goto(address + diagram, wait_until="networkidle")
        height = await page.evaluate(
            "() => Math.min(...[...document.querySelectorAll('.mermaid')]"
            ".map(one => one.tagName === 'PRE' ? 0 : one.getBoundingClientRect().height))")
        if not 50 < height < 10_000:
            problems.append(f"{diagram}: a diagram was not drawn")
        await page.close()

    page, _ = await page_with()
    await page.goto(address, wait_until="networkidle")
    theme = "() => document.body.getAttribute('data-md-color-scheme')"
    before = await page.evaluate(theme)
    await page.click(".md-header [data-md-component=palette] :is(label, button):visible")
    await page.wait_for_function(f"before => ({theme})() !== before", arg=before)
    await page.click(".md-search__button")
    await page.keyboard.type("endpoint")
    await page.locator("a[role=option][href*='options/']").first.wait_for()
    await context.close()
    return problems


async def look(chromium, view, address, axe):
    """Opens one page as a reader does who has never been there."""
    context = await chromium.new_context(
        color_scheme=view.theme, viewport={"width": view.width, "height": 900},
        reduced_motion="reduce")
    try:
        page = await context.new_page()
        page.set_default_timeout(TIME_LIMIT)
        others = []
        refused = []
        page.on("console", lambda message: refused.append(message.text)
                if "Content Security Policy" in message.text else None)
        page.on("request", lambda request: others.append(request.url)
                if not request.url.startswith((address, "data:", "blob:")) else None)
        await page.goto(address + view.page, wait_until="networkidle")
        # A diagram is drawn after the page is loaded.
        await page.wait_for_function(
            "() => !document.querySelector('pre.mermaid, .mermaid[data-loading]')")
        overflow = await page.evaluate(OVERFLOW)
        await page.evaluate("() => document.querySelectorAll('details')"
                            ".forEach(one => { one.open = true; })")
        await page.evaluate(axe)
        violations = await page.evaluate(AXE, list(RULES))
        logos = [one for one in await page.evaluate(LOGOS) if one[0] == "header"]
        if view.width == NARROW:
            # The script of the theme has put a button in the place of a label.
            await page.click(".md-header [data-md-component=drawer]")
            await page.wait_for_function(IN_VIEW)
            violations += await page.evaluate(AXE, list(RULES))
            logos = await page.evaluate(LOGOS)
        else:
            # The choice of a theme is the only thing that may be stored.
            await page.click(".md-header [data-md-component=palette] :is(label, button):visible")
        return {"violations": [list(one) for one in dict.fromkeys(map(tuple, violations))],
                "cookies": [cookie["name"] for cookie in await context.cookies()],
                "others": others, "refused": refused, "stored": await page.evaluate(STORED),
                "overflow": overflow, "logos": logos}
    finally:
        await context.close()
