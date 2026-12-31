"""Exercise the local public server without external requests or live submissions."""
import argparse
import shutil
import time
from playwright.sync_api import sync_playwright, expect

parser = argparse.ArgumentParser()
parser.add_argument("--port", type=int, default=3000)
parser.add_argument("--host", choices=["localhost", "127.0.0.1"], default="localhost")
parser.add_argument("--offline", action="store_true", help="Expect a disconnected Spring backend")
args = parser.parse_args()
base = f"http://{args.host}:{args.port}"
product = "/products/hoegaarden-belgian-white"


def visit(path, **options):
    page = browser.new_page(**options)
    page.set_default_timeout(10000)
    page.route("**/*", lambda route: route.continue_()
               if route.request.url.startswith(base + "/") else route.abort())
    assert page.goto(base + path).ok
    expect(page.locator(".gate")).to_be_visible()
    return page


def accept(page):
    page.locator('[value=yes]').click()
    expect(page.locator(".gate")).to_have_count(0)
    expect(page.locator(".siteHeader")).to_be_visible()


def offline():
    page = visit("/")
    accept(page)
    expect(page.locator("#messageStatus")).to_contain_text("357-9631")
    expect(page.locator("#shelves details")).to_have_count(6)
    assert page.evaluate("document.querySelector('.brand img').naturalWidth > 0")
    assert page.goto(base + product).status == 503
    expect(page.locator("body")).to_contain_text("357-9631")
    assert page.goto(base + "/").ok
    page.close()


def online():
    for path in ("/pickup.html", "/departments/beer", "/catalog.html?q=Hoegarden&sort=az", product):
        page = visit(path, viewport={"width":768,"height":1024})
        if path == product:
            assert page.locator("link[rel=canonical]").get_attribute("href") == base + product
            assert "Hoegaarden" in page.locator("script[type='application/ld+json']").text_content()
            expect(page.locator("[data-add]")).to_be_hidden()
        page.reload()
        accept(page)
        assert page.url == base + path
        cookie = page.context.cookies()[0]
        assert cookie["expires"] == -1 and cookie["httpOnly"] and cookie["sameSite"] == "Lax"
        page.reload()
        expect(page.locator(".gate")).to_have_count(0)
        page.close()

    page = visit("/")
    page.locator(".gate input").check()
    accept(page)
    assert abs(page.context.cookies()[0]["expires"] - time.time() - 30*86400) < 120
    assert page.locator("a[href^='tel:']").first.get_attribute("href") == "tel:+17753579631"
    assert "4794+N+Virginia" in page.locator("a[href*='maps/dir']").first.get_attribute("href")
    page.close()

    page = visit(product)
    page.locator("[value=no]").click()
    expect(page.get_by_text("Access restricted")).to_be_visible()
    for path in ["/",product,"/catalog.html","/pickup.html","/catalog.json"]:
        assert page.goto(base + path).status == 403
        assert "Hoegaarden" not in page.content()
        expect(page.locator("button")).to_have_count(0)
    page.close()

    page = visit("/")
    page.context.clear_cookies()
    page.locator("[value=yes]").click()
    expect(page.get_by_text("Cookies are required")).to_be_visible()
    page.close()

    page = visit("/", java_script_enabled=False, reduced_motion="reduce")
    accept(page)
    for selector in ("#messageForm","#chatForm"):
        assert page.locator(selector).get_attribute("method") == "post"
        expect(page.locator(selector + " button")).to_be_disabled()
    page.locator("#messageForm [name=email]").fill("test@example.invalid")
    page.locator("#messageForm [name=email]").press("Enter")
    assert page.url == base + "/"
    expect(page.locator("#messageForm")).to_contain_text("357-9631")
    page.goto(base + "/pickup.html")
    assert page.locator("#pickupForm").get_attribute("method") == "post"
    expect(page.locator("#pickupForm button")).to_be_disabled()
    page.close()


with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=shutil.which("chromium"))
    offline() if args.offline else online()
    browser.close()
    print("Offline flow passed" if args.offline else "Age, privacy and destination checks passed")
