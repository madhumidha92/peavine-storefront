"""Compare full-page screenshots of the local storefront. Never submit customer data."""
import argparse
import io
import pathlib
import shutil

from PIL import Image, ImageChops
from playwright.sync_api import sync_playwright, expect

parser = argparse.ArgumentParser()
parser.add_argument("--port", type=int, default=3000)
parser.add_argument("--record-gate", action="store_true", help="Create only age screenshots")
parser.add_argument("--portable", action="store_true", help="Check layout without machine-specific pixel comparison")
parser.add_argument("--host", choices=["localhost", "127.0.0.1"], default="localhost")
parser.add_argument("--record", action="store_true", help="Replace reviewed baselines")
args = parser.parse_args()
base = f"http://{args.host}:{args.port}"
folder = pathlib.Path(__file__).parent
failed = []

def capture(page, name, record):
    path = folder / name
    data = page.screenshot(full_page=name.startswith("home-"), animations="disabled")
    if args.portable:
        assert len(data) > 10000
        print(name, "captured without pixel comparison")
        return
    if record:
        path.write_bytes(data)
    else:
        actual = Image.open(io.BytesIO(data)).convert("RGB")
        expected = Image.open(path).convert("RGB")
        # Chromium occasionally rasterizes 19 cart-edge pixels differently.
        changed = None
        if actual.size == expected.size:
            r, g, b = ImageChops.difference(actual, expected).split()
            mask = ImageChops.lighter(ImageChops.lighter(r, g), b)
            changed = sum(mask.histogram()[1:])
            print("Changed pixels", changed)
        if changed is None or changed > 25:
            failed.append(name)
            pathlib.Path("actual-" + name).write_bytes(data)
    print(name, "recorded" if record else "changed" if name in failed else "matched")

with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=shutil.which("chromium"))
    print("Chromium", browser.version)
    for width, height in [(1440, 900), (390, 844)]:
        page = browser.new_page(viewport={"width": width, "height": height},
                                device_scale_factor=1, locale="en-US", reduced_motion="reduce")
        page.set_default_timeout(10000)
        errors = []
        page.on("pageerror", lambda error: errors.append(str(error)))
        page.route("**/*", lambda route: route.continue_()
                   if route.request.url.startswith(base + "/") else route.abort())
        response = page.goto(base + "/", wait_until="networkidle")
        assert response.ok and response.url == base + "/"
        dialog = page.get_by_role("dialog")
        expect(dialog).to_be_visible()
        expect(page.locator(".gate button").first).to_be_focused()
        page.keyboard.press("Shift+Tab")
        expect(page.locator(".gate input")).to_be_focused()
        page.keyboard.press("Tab")
        page.keyboard.press("Escape")
        page.mouse.click(1, 1)
        expect(dialog).to_be_visible()
        assert page.evaluate("document.querySelector('[inert]').inert && getComputedStyle(document.body).overflow === 'hidden'")
        assert page.locator(".gate").bounding_box()["width"] <= width
        capture(page, f"age-{width}x{height}.png", args.record_gate)
        page.locator('button[value=yes]').click()
        expect(page.locator("#shelves details")).to_have_count(6)
        expect(page.locator("#messageStatus")).to_contain_text("aren’t enabled")
        expect(page.locator("[data-cart-count]")).to_have_text("0")
        assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
        page.mouse.move(1, 1)
        page.evaluate("document.fonts.ready.then(() => true)")
        page.evaluate("async () => {const img = new Image(); img.src='/hero.webp'; await img.decode()}")
        capture(page, f"home-{width}x{height}.png", args.record)
        if width == 390:
            page.evaluate("""() => {
                document.body.style.fontFamily = '"DejaVu Sans", monospace';
                dispatchEvent(new Event("resize"));
            }""")
            assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
            page.evaluate("""() => {
                document.body.style.fontFamily = "";
                dispatchEvent(new Event("resize"));
            }""")
        page.get_by_role("link", name="Browse the catalog").click()
        page.locator("#search").fill("Hoegarden beer near me")
        page.locator('#results a[href="/products/hoegaarden-belgian-white"]').click()
        page.wait_for_load_state("networkidle")
        page.locator("[data-add]").click()
        expect(page.locator("[data-cart-count]")).to_have_text("1")
        page.locator("[data-header-cart]").click()
        expect(page.locator("#cartItems strong")).to_contain_text("Hoegaarden")
        page.wait_for_load_state("networkidle")
        page.locator("#cartItems select").select_option("2")
        page.reload()
        expect(page.locator("#cartStatus")).to_have_text("2 items selected")
        page.get_by_role("button", name="Remove Hoegaarden", exact=False).click()
        expect(page.locator("[data-cart-count]")).to_have_text("0")
        assert not errors, errors
        page.close()
    browser.close()
if failed:
    raise SystemExit("Homepage changed: " + ", ".join(failed))
