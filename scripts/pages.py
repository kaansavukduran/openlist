"""Package the verified release for a Cloudflare Pages direct upload."""
import hashlib
import pathlib
import shutil
import sys

root = pathlib.Path(__file__).resolve().parents[1]
build = root / 'build'
apk = build / 'OpenList.apk'
digest = hashlib.sha256(apk.read_bytes()).hexdigest()
if digest != (build / 'OpenList.apk.sha256').read_text().split()[0]:
    sys.exit('APK doğrulanamadı')
if apk.stat().st_size > 25 * 1024**2:
    sys.exit('Cloudflare Pages dosya sınırı aşıldı. R2 gerekir.')
dist = build / 'pages'
dist.mkdir(exist_ok=True)
for path in [apk, build / 'OpenList.apk.sha256', root / 'site/icon.svg', root / 'site/_headers']:
    shutil.copyfile(path, dist / path.name)
size = f'{apk.stat().st_size / 10**6:.1f}'.replace('.', ',')
version = sys.argv[1].removeprefix('v')
if not all(segment.isdecimal() for segment in version.split('.')):
    sys.exit('Geçersiz sürüm')
html = (root / 'site/index.html').read_text()
(dist / 'index.html').write_text(html.replace('__VERSION__', version).replace('__SHA__', digest).replace('__SIZE__', size))
shutil.make_archive(str(build / 'OpenList-Pages'), 'zip', dist)
