"""Exercise only an isolated loopback catalog. Never print credentials or capture enrollment."""
import argparse
import secrets
import shutil
import subprocess
import sys
import time
from pathlib import Path
import pyotp
from playwright.sync_api import sync_playwright, expect

parser = argparse.ArgumentParser()
parser.add_argument("--bootstrap-compose-fixture", action="store_true")
parser.add_argument("--screenshots", type=Path)
args = parser.parse_args()
email = "owner@example.test"
if args.bootstrap_compose_fixture:
    base = "http://localhost:3000"
    password = secrets.token_urlsafe(25)
    command = ["docker", "compose", "exec", "-T", "api", "java", "-jar", "/app/peavine.jar", "--init-owner"]
    for first in [True, False]:
        result = subprocess.run(command, input=f"{email}\nAlex Morgan\n{password}\n",
                                text=True, capture_output=True, timeout=90)
        assert (result.returncode == 0) == first, "Unexpected bootstrap result"
        if first:
            assert "Owner created" in result.stdout
        else:
            assert "Already initialized" in result.stdout + result.stderr
else:
    base = "http://127.0.0.1:3300"
    password = sys.stdin.readline().strip()
    assert password


def capture(name):
    if args.screenshots:
        args.screenshots.mkdir(exist_ok=True, parents=True)
        page.screenshot(path=args.screenshots / (name+".png"), full_page=True)


with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=shutil.which("chromium"))
    context = browser.new_context(viewport={"width": 1440, "height": 960})
    context.set_default_timeout(12000)
    page = context.new_page()
    context.route("**/*", lambda route: route.continue_()
               if route.request.url.startswith(base + "/") else route.abort())
    page.goto(base + "/admin")
    expect(page.get_by_role("heading", name="Staff sign in")).to_be_visible()
    assert page.request.get(base + "/admin/api/me").status == 401
    assert page.request.post(base + "/admin/api/login", data={}, headers={"Origin":base}).status == 403
    capture("login")
    page.get_by_label("Email address").fill(email)
    page.get_by_label("Password").fill(password)
    page.get_by_role("button", name="Continue").click()
    key = page.locator(".setup").inner_text()
    page.get_by_label("Verification code").fill(pyotp.TOTP(key).now())
    page.get_by_role("button", name="Verify and sign in").click()
    expect(page.locator(".codes code")).to_have_count(8)
    recovery = page.locator(".codes code").first.inner_text()
    page.get_by_text("I saved my codes").click()
    expect(page.get_by_role("heading", name="Catalog overview")).to_be_visible()
    expect(page.locator(".metrics strong").first).to_have_text("343")
    assert "no-store" in page.request.get(base + "/admin/api/me").headers["cache-control"]
    assert "noindex" in page.request.get(base + "/admin/dashboard").headers["x-robots-tag"]
    assert "admin" not in page.request.get(base + "/sitemap.xml").text()
    assert all(c["httpOnly"] and c["sameSite"] == "Strict" for c in page.context.cookies() if c["name"].startswith("PV_"))
    capture("dashboard-desktop")
    page.set_viewport_size({"width":390,"height":844})
    assert page.evaluate("document.documentElement.scrollWidth<=innerWidth")
    capture("dashboard-mobile")
    page.get_by_label("Toggle navigation").click()
    page.get_by_role("link", name="Products", exact=True).click()
    expect(page.locator("table tbody tr")).to_have_count(20)
    page.get_by_label("Product name").fill("Hoegaarden")
    page.get_by_role("button", name="Hoegaarden Belgian White").click()
    expect(page.get_by_role("dialog")).to_contain_text("Reference product")
    assert page.request.post(base + "/admin/api/edit", data={}, headers={"Origin":base}).status == 403
    assert page.request.post(base + "/admin/api/edit", data={}, headers={"Origin":"https://elsewhere.test"}).status == 403
    page.get_by_role("button", name="Edit details").click()
    expect(page.get_by_role("button", name="Save changes")).to_be_disabled()
    assert page.locator("dialog").evaluate("node => node.scrollWidth <= node.clientWidth")
    capture("edit-mobile")
    page.set_viewport_size({"width":1440,"height":960})
    capture("edit-desktop")
    original = page.get_by_role("textbox", name="Description", exact=True).input_value()
    assert original
    product = base + "/products/hoegaarden-belgian-white"
    assert page.request.get(product).status == 200

    def open_product(tab):
        tab.get_by_role("button", name="Hoegaarden Belgian White").click()
        expect(tab.get_by_role("dialog")).to_be_visible()

    def confirm(tab, action):
        tab.get_by_label("Current password").fill(password)
        tab.get_by_role("button", name=action, exact=True).click()

    stale = page.context.new_page()
    stale.goto(base + "/admin/products")
    stale.get_by_label("Product name").fill("Hoegaarden")
    open_product(stale)
    stale.get_by_role("button", name="Edit details").click()
    stale.get_by_role("textbox", name="Description", exact=True).fill("Outdated synthetic edit")
    marker = "Temporary synthetic catalog check " + secrets.token_hex(4)
    page.get_by_role("textbox", name="Description", exact=True).fill(marker)
    confirm(page, "Save changes")
    expect(page.get_by_text("Saved.", exact=False)).to_be_visible()
    confirm(stale, "Save changes")
    expect(stale.get_by_role("dialog").get_by_role("alert")).to_contain_text("listings changed")
    stale.get_by_role("button", name="Discard and reload").click()
    expect(stale.get_by_role("dialog")).to_contain_text(marker)
    stale.close()
    deadline = time.monotonic()+42
    while marker not in page.request.get(product).text():
        assert time.monotonic()<deadline, "Public cache did not refresh"
        time.sleep(1)
    open_product(page)
    page.get_by_role("button", name="Edit details").click()
    page.get_by_role("textbox", name="Description", exact=True).fill(original)
    confirm(page, "Save changes")
    expect(page.get_by_role("dialog")).to_have_count(0)
    for button, action, result in [("Hide at this store","Hide listing","Hidden"),
                                    ("Publish at this store","Publish listing","Visible")]:
        open_product(page)
        page.get_by_role("button", name=button).click()
        if result=="Hidden":
            capture("visibility")
        confirm(page, action)
        expect(page.get_by_role("dialog")).to_have_count(0)
        expect(page.locator("table tbody tr")).to_contain_text(result)
    open_product(page)
    expect(page.get_by_role("dialog")).to_contain_text(original)
    page.get_by_role("button", name="Close").click()
    page.set_viewport_size({"width":1440,"height":960})
    page.get_by_text("Clear filters").click()
    expect(page.locator("table tbody tr")).to_have_count(20)
    capture("products")
    page.get_by_role("link", name="Staff accounts").click()
    page.get_by_text("+ Add account").click()
    page.get_by_label("Display name").fill("Test Clerk")
    page.get_by_label("Email address").fill("clerk@example.test")
    page.get_by_label("Temporary password").fill(secrets.token_urlsafe(25))
    page.get_by_label("Confirm your current password").fill(password)
    page.get_by_role("button", name="Save changes").click()
    expect(page.locator("table")).to_contain_text("Test Clerk")
    page.get_by_role("link", name="Audit log").click()
    expect(page.locator("table")).to_contain_text("ROLE_ASSIGNED")
    for action in ["PRODUCT_EDITED","LISTING_HIDDEN","LISTING_PUBLISHED"]:
        expect(page.locator("table")).to_contain_text(action)
    assert marker not in page.locator("table").inner_text()
    page.get_by_label("Sign out").click()
    page.wait_for_url(base + "/admin/login")
    assert page.request.get(base + "/admin/api/me").status == 401
    page.get_by_label("Email address").fill(email)
    page.get_by_label("Password").fill(password)
    page.get_by_text("Continue").click()
    page.get_by_label("Verification code").fill(recovery)
    page.get_by_role("button", name="Verify and sign in").click()
    expect(page.get_by_role("heading", name="Catalog overview")).to_be_visible()
    page.get_by_label("Sign out").click()
    page.wait_for_url(base + "/admin/login")
    browser.close()
    print("Staff authentication, dashboard, editing, public refresh, conflict, listing, account, audit and recovery workflows passed")
