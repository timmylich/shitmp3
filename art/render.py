"""Renders art.html to PNGs with headless Edge/Chrome, then cuts the store panorama into phone screenshots.

  python art/render.py            (needs Pillow; set BROWSER to chrome/msedge if it is not found)

Outputs: docs/img/banner-<lang>.jpg (README), hero-<lang>.png (site), fastlane/metadata/android/<locale>/images/ (featureGraphic, icon, phoneScreenshots/01..06.jpg).
"""
import os, shutil, subprocess, sys, tempfile, time
from pathlib import Path
from PIL import Image

ART = Path(__file__).resolve().parent
ROOT = ART.parent
SIZES = {'hero': (1300, 1200), 'banner': (2400, 1260), 'feature': (1024, 500), 'store': (6480, 1920)}


def browser():
    for c in [os.environ.get('BROWSER'), 'msedge', 'chrome', 'chromium', 'google-chrome',
              r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe', r'C:\Program Files\Google\Chrome\Application\chrome.exe']:
        if c and (shutil.which(c) or Path(c).exists()):
            return shutil.which(c) or c
    sys.exit('No Chrome/Edge found: set BROWSER')


def shot(lang, view, out):
    w, h = SIZES[view]
    url = (ART / 'art.html').as_uri() + f'?lang={lang}&view={view}'
    out.parent.mkdir(parents=True, exist_ok=True)
    out.unlink(missing_ok=True)
    subprocess.run([browser(), '--headless=new', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1',
                    '--allow-file-access-from-files', '--virtual-time-budget=3000',
                    f'--user-data-dir={Path(tempfile.gettempdir()) / "shitmp3-art"}',  # a separate profile: works while the browser is open
                    # Headless viewports come out a little smaller than the window; the extra is cropped below.
                    f'--window-size={w + 200},{h + 300}', f'--screenshot={out}', '--default-background-color=00000000', url], check=True, capture_output=True)
    # Edge's launcher may return before the headless child has written the file.
    for _ in range(120):
        if out.exists() and out.stat().st_size > 0:
            break
        time.sleep(0.5)
    time.sleep(0.5)
    im = Image.open(out)
    if im.size != (w, h):  # some browser builds add a few pixels; keep exact store sizes
        im.crop((0, 0, w, h)).save(out)
    return out


def jpg(png, out):
    # Opaque images as JPEG: a fraction of the size in git and on the page.
    Image.open(png).convert('RGB').save(out, quality=92)
    png.unlink()


def main():
    for lang in ['ru', 'en']:
        jpg(shot(lang, 'banner', ART / f'_banner-{lang}.png'), ROOT / 'docs' / 'img' / f'banner-{lang}.jpg')
        shot(lang, 'hero', ROOT / 'docs' / 'img' / f'hero-{lang}.png')
        # Store images in the fastlane layout, which F-Droid and Play tooling read.
        img = ROOT / 'fastlane' / 'metadata' / 'android' / {'ru': 'ru-RU', 'en': 'en-US'}[lang] / 'images'
        store = img / 'phoneScreenshots'
        store.mkdir(parents=True, exist_ok=True)
        shot(lang, 'feature', img / 'featureGraphic.png')
        shutil.copy(ART / 'icon.png', img / 'icon.png')
        pano = shot(lang, 'store', ART / f'_store-{lang}.png')
        im = Image.open(pano).convert('RGB')
        for i in range(6):
            im.crop((i * 1080, 0, (i + 1) * 1080, 1920)).save(store / f'{i + 1:02}.jpg', quality=92)
        im.resize((im.width // 3, im.height // 3), Image.LANCZOS).save(ROOT / 'docs' / 'img' / f'store-{lang}.jpg', quality=90)
        pano.unlink()
        print(lang, 'done')


if __name__ == '__main__':
    main()
