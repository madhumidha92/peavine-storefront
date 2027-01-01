"""Exercise only an isolated loopback catalog. Never print credentials or capture enrollment."""
import argparse
import secrets
import shutil
import subprocess
import sys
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
    page = browser.new_page(viewport={"width": 1440, "height": 960})
    page.set_default_timeout(12000)
    page.route("**/*", lambda route: route.continue_()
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
    print("Staff authentication, dashboard, catalog, account, audit and recovery workflows passed")
