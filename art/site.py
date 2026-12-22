"""Generates the GitHub Pages site: docs/index.html (Russian, default) and docs/en/index.html. Run: python art/site.py"""
import os
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'docs'))
REPO = 'https://github.com/timmylich/shitmp3'
ICON = {
  'slow': 'M13.05 9.79L10 7.5v9l3.05-2.29L16 12zM11 4.07V2.05c-2.01.2-3.84 1-5.32 2.21L7.1 5.69A7.94 7.94 0 0111 4.07zM5.69 7.1L4.26 5.68A9.95 9.95 0 002.05 11h2.02c.18-1.46.76-2.79 1.62-3.9zM4.07 13H2.05c.2 2.01 1 3.84 2.21 5.32l1.43-1.43A7.87 7.87 0 014.07 13zm1.61 6.74A9.98 9.98 0 0011 21.95v-2.02a7.94 7.94 0 01-3.9-1.62l-1.42 1.43zM22 12c0 5.16-3.92 9.42-8.95 9.95v-2.02C16.97 19.41 20 16.05 20 12s-3.03-7.41-6.95-7.93V2.05C18.08 2.58 22 6.84 22 12z',
  'down': 'M5 20h14v-2H5v2zM19 9h-4V3H9v6H5l7 7 7-7z',
  'cut': 'M9.64 7.64c.23-.5.36-1.05.36-1.64 0-2.21-1.79-4-4-4S2 3.79 2 6s1.79 4 4 4c.59 0 1.14-.13 1.64-.36L10 12l-2.36 2.36C7.14 14.13 6.59 14 6 14c-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4c0-.59-.13-1.14-.36-1.64L12 14l7 7h3v-1L9.64 7.64zM6 8a2 2 0 110-4 2 2 0 010 4zm0 12a2 2 0 110-4 2 2 0 010 4zM19 3l-6 6 2 2 7-7V3z',
  'quote': 'M6 17h3l2-4V7H5v6h3zm8 0h3l2-4V7h-6v6h3z',
  'palette': 'M12 3a9 9 0 000 18c.83 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c2.76 0 5-2.24 5-5 0-4.42-4.03-8-9-8zm-5.5 9a1.5 1.5 0 110-3 1.5 1.5 0 010 3zm3-4a1.5 1.5 0 110-3 1.5 1.5 0 010 3zm5 0a1.5 1.5 0 110-3 1.5 1.5 0 010 3zm3 4a1.5 1.5 0 110-3 1.5 1.5 0 010 3z',
  'moon': 'M12.34 2.02C6.59 1.82 2 6.42 2 12c0 5.52 4.48 10 10 10 3.71 0 6.93-2.02 8.66-5.02-7.51-.25-12.09-8.43-8.32-14.96z',
  'edit': 'M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 000-1.41l-2.34-2.34a1 1 0 00-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z',
  'eq': 'M10 20h4V4h-4v16zm-6 0h4v-8H4v8zM16 9v11h4V9h-4z',
  'list': 'M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18A3 3 0 1019 17V8h3V6h-5z',
  'car': 'M18.92 6.01C18.72 5.42 18.16 5 17.5 5h-11c-.66 0-1.21.42-1.42 1.01L3 12v8c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-1h12v1c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-8l-2.08-5.99zM6.5 16a1.5 1.5 0 110-3 1.5 1.5 0 010 3zm11 0a1.5 1.5 0 110-3 1.5 1.5 0 010 3zM5 11l1.5-4.5h11L19 11H5z',
  'lock': 'M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zM9 8V6c0-1.66 1.34-3 3-3s3 1.34 3 3v2H9z',
  'globe': 'M12 2a10 10 0 100 20 10 10 0 000-20zm6.93 6h-2.95a15.65 15.65 0 00-1.38-3.56A8.03 8.03 0 0118.93 8zM12 4.04c.83 1.2 1.48 2.53 1.91 3.96h-3.82c.43-1.43 1.08-2.76 1.91-3.96zM4.26 14a7.82 7.82 0 010-4h3.38a16.5 16.5 0 000 4H4.26zm.82 2h2.95c.32 1.25.78 2.45 1.38 3.56A7.99 7.99 0 015.08 16zm2.95-8H5.08a7.99 7.99 0 014.33-3.56A15.65 15.65 0 008.03 8zM12 19.96c-.83-1.2-1.48-2.53-1.91-3.96h3.82c-.43 1.43-1.08 2.76-1.91 3.96zM14.34 14H9.66a14.7 14.7 0 010-4h4.68a14.7 14.7 0 010 4zm.25 5.56c.6-1.11 1.06-2.31 1.38-3.56h2.95a8.03 8.03 0 01-4.33 3.56zM16.36 14a16.5 16.5 0 000-4h3.38a7.82 7.82 0 010 4h-3.38z',
}
GH = '<svg viewBox="0 0 24 24"><path d="M12 .5a11.5 11.5 0 00-3.64 22.41c.58.1.79-.25.79-.56v-2c-3.2.7-3.88-1.37-3.88-1.37-.53-1.33-1.28-1.69-1.28-1.69-1.05-.71.08-.7.08-.7 1.16.08 1.77 1.19 1.77 1.19 1.03 1.77 2.7 1.26 3.36.96.1-.75.4-1.26.73-1.55-2.56-.29-5.25-1.28-5.25-5.69 0-1.26.45-2.29 1.19-3.1-.12-.29-.52-1.46.11-3.05 0 0 .97-.31 3.17 1.18a10.9 10.9 0 015.77 0c2.2-1.49 3.17-1.18 3.17-1.18.63 1.59.23 2.76.11 3.05.74.81 1.19 1.84 1.19 3.1 0 4.42-2.7 5.39-5.27 5.68.41.36.78 1.06.78 2.14v3.17c0 .31.21.67.8.56A11.5 11.5 0 0012 .5z"/></svg>'
DL = f'<svg viewBox="0 0 24 24"><path d="{ICON["down"]}"/></svg>'

L = {
 'ru': dict(
   path='index.html', root='', title='Shit MP3 — музыкальный плеер для Android с Slowed × Reverb',
   desc='Бесплатный плеер для Android с открытым кодом: Slowed × Reverb, скачивание с YouTube, SoundCloud и VK, импорт ссылок Spotify, обрезка, караоке-тексты и кастомизация. Без рекламы.',
   nav=('Возможности', 'Установка', 'Вопросы'),
   h1='Музыкальный плеер<br><span class="grad">с характером</span>',
   lead='Slowed × Reverb, скачивание откуда угодно, обрезка и караоке-тексты. Бесплатно, без рекламы и трекеров, с открытым кодом.',
   dl='Скачать APK', gh='Исходный код', note='Android 10 и новее · arm64',
   feat_h='Всё, чего не хватало в обычном плеере',
   feats=[
     ('slow', 'Slowed × Reverb', 'Скорость ×0.5–×2 с тоном, как у пластинки, и реверб прямо в плеере. Для трека, подборки или всего плеера.'),
     ('down', 'Скачивание отовсюду', 'YouTube, SoundCloud, VK и сотни сайтов через yt-dlp. Треки из Spotify ищутся на YouTube. Длинные плейлисты могут загрузиться частично.'),
     ('cut', 'Обрезка', 'Карта громкости показывает припев. Сохраните обрезку или отдельный файл «Название (1)» и поставьте его на звонок.'),
     ('edit', 'Полное редактирование', 'Название, исполнитель, альбом, жанр, год, обложка и тексты для каждого трека.'),
     ('quote', 'Караоке-тексты', 'Синхронные тексты из LRCLIB находятся сами, строка подсвечивается по мере пения. Можно расставить метки самому.'),
     ('palette', 'Кастомизация', 'Акцентные цвета, градиенты и свой фон, 6 иконок приложения, ярлык со своим названием.'),
     ('moon', 'Для слушания', 'Таймер сна с затуханием, повтор куска A-B, плавные переходы, выравнивание громкости, визуализатор.'),
     ('eq', 'Эквалайзер', 'Системные пресеты и полосы, переключение пресета одной кнопкой в плеере.'),
     ('list', 'Библиотека', 'Папка Music/ сама становится библиотекой. Исполнители, альбомы, подборки, плейлисты, импорт и экспорт M3U.'),
     ('car', 'Виджет и Android Auto', 'Виджет на рабочий стол, управление из шторки и библиотека в машине.'),
     ('lock', 'Приватно', 'Никакой аналитики и рекламы. Метаданные, плейлисты, тексты и настройки сохраняются в JSON. Аудио и картинки храните отдельно.'),
     ('globe', '8 вариантов интерфейса', 'Русский, English, српски (ћирилица и latinica), Deutsch, Français, українська, polski.'),
   ],
   shots_h='Как это выглядит',
   inst_h='Установка',
   steps=[('Скачайте APK', 'Последняя версия всегда на странице Releases на GitHub.'), ('Разрешите установку', 'Android спросит разрешение на установку из браузера или файлового менеджера.'), ('Слушайте', 'Разрешите доступ к музыке, чтобы увидеть треки из Music/. Остальное можно скачать во вкладке «Онлайн».')],
   faq_h='Вопросы',
   faq=[
     ('Где скачать приложение?', 'Скачайте APK для arm64 на странице GitHub Releases. В том же репозитории есть исходный код.'),
     ('Как работает Spotify?', 'Spotify отдаёт только названия треков. Приложение находит каждый трек на YouTube и подписывает его по данным Spotify. Звук самого Spotify защищён и не скачивается.'),
     ('А музыка VK?', 'Аудиозаписи VK закрыты без входа в аккаунт, поэтому их скачать нельзя. Видео и клипы VK по ссылке работают.'),
     ('Android Auto не видит приложение', 'Приложения не из Play Store Android Auto показывает только с включёнными «Неизвестными источниками» в настройках разработчика Android Auto.'),
     ('Что уходит в сеть?', 'Сеть используется для поиска, превью, загрузок и обновления yt-dlp. Для поиска текста в LRCLIB отправляются название, исполнитель и длительность трека. Автопоиск можно отключить.'),
   ],
   foot=('Лицензия AGPL-3.0', 'Telegram', 'Поддержать проект', 'Скачивайте только то, на что у вас есть права.'),
   banner='img/banner-ru.jpg', store='img/store-ru.jpg', alt='Возможности Shit MP3',
 ),
 'en': dict(
   path='en/index.html', root='../', title='Shit MP3 — Android music player with Slowed × Reverb',
   desc='Free, open-source Android music player: Slowed × Reverb, downloads from YouTube, SoundCloud and VK, Spotify link import, trimming, karaoke lyrics and deep customisation. No ads.',
   nav=('Features', 'Install', 'FAQ'),
   h1='A music player<br><span class="grad">with attitude</span>',
   lead='Slowed × Reverb, downloads from anywhere, trimming and karaoke lyrics. Free, with no ads or trackers, and open source.',
   dl='Download APK', gh='Source code', note='Android 10 or newer · arm64',
   feat_h='Everything a plain player is missing',
   feats=[
     ('slow', 'Slowed × Reverb', 'Speed ×0.5–×2 with the pitch following, like a record, and reverb right in the player. Per track, per selection or for everything.'),
     ('down', 'Download from anywhere', 'YouTube, SoundCloud, VK and hundreds of sites via yt-dlp. Spotify links are matched on YouTube. Long playlists may be incomplete.'),
     ('cut', 'Trimming', 'A loudness map shows where the chorus is. Save the trim, or a separate file “Name (1)”, and set it as your ringtone.'),
     ('edit', 'Full editing', 'Title, artist, album, genre, year, cover and lyrics for every track.'),
     ('quote', 'Karaoke lyrics', 'Synced lyrics from LRCLIB are found automatically and light up as they are sung. You can also stamp lines yourself.'),
     ('palette', 'Customisation', 'Accent colours, gradients and your own background, 6 app icons, a shortcut with your own name.'),
     ('moon', 'Made for listening', 'Sleep timer with fade-out, A-B loop, smooth transitions, loudness levelling, visualizer.'),
     ('eq', 'Equalizer', 'System presets and bands; switch presets with one button in the player.'),
     ('list', 'Library', 'Your Music/ folder becomes the library by itself. Artists, albums, smart lists, playlists, M3U import and export.'),
     ('car', 'Widget and Android Auto', 'A home-screen widget, notification controls and your library in the car.'),
     ('lock', 'Private', 'No analytics, no ads. Export library metadata, playlists, lyrics and settings as JSON. Keep audio and images separately.'),
     ('globe', '8 interface options', 'Русский, English, српски (ћирилица и latinica), Deutsch, Français, українська, polski.'),
   ],
   shots_h='How it looks',
   inst_h='Install',
   steps=[('Download the APK', 'The latest version is always on the GitHub Releases page.'), ('Allow the install', 'Android asks to allow installs from your browser or file manager.'), ('Listen', 'Grant audio access to see indexed tracks in Music/ and download the rest in the Online tab.')],
   faq_h='FAQ',
   faq=[
     ('Where can I get the app?', 'Download the arm64 APK from GitHub Releases. The source code is available in the same repository.'),
     ('How does Spotify work?', 'Spotify only gives out track names. The app finds each track on YouTube and tags it with Spotify’s data. Spotify’s own audio is protected and is not downloaded.'),
     ('What about VK music?', 'VK audio is closed without signing in, so it cannot be downloaded. VK videos and clips work by link.'),
     ('Android Auto does not show the app', 'For apps not installed from the Play Store, turn on “Unknown sources” in Android Auto’s developer settings.'),
     ('What goes over the network?', 'Search, previews, downloads and yt-dlp updates use the network. Lyrics lookup sends the track title, artist and duration to LRCLIB. You can turn off automatic lookup.'),
   ],
   foot=('AGPL-3.0 licence', 'Telegram', 'Support the project', 'Only download what you have the rights to.'),
   banner='img/banner-en.jpg', store='img/store-en.jpg', alt='Shit MP3 features',
 ),
}

for lang, d in L.items():
    r = d['root']
    ic = lambda n: f'<svg viewBox="0 0 24 24"><path d="{ICON[n]}"/></svg>'
    feats = ''.join(f'<div class="card"><div class="ic">{ic(n)}</div><h3>{h}</h3><p>{p}</p></div>' for n, h, p in d['feats'])
    steps = ''.join(f'<div class="card"><h3>{h}</h3><p>{p}</p></div>' for h, p in d['steps'])
    faq = ''.join(f'<details><summary>{q}</summary><p>{a}</p></details>' for q, a in d['faq'])
    html = f'''<!DOCTYPE html>
<html lang="{lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{d['title']}</title>
<meta name="description" content="{d['desc']}">
<meta property="og:title" content="{d['title']}">
<meta property="og:description" content="{d['desc']}">
<meta property="og:image" content="https://timmylich.github.io/shitmp3/{d['banner']}">
<meta name="theme-color" content="#07070c">
<link rel="icon" href="{r}img/icon.png">
<link rel="alternate" hreflang="ru" href="https://timmylich.github.io/shitmp3/">
<link rel="alternate" hreflang="en" href="https://timmylich.github.io/shitmp3/en/">
<link rel="stylesheet" href="{r}style.css">
</head>
<body>
<div class="blobs"><i></i><i></i><i></i></div>
<div class="wrap">
  <nav>
    <a class="logo" href="{r}{'' if lang == 'ru' else 'en/'}"><img src="{r}img/icon.png" alt="">Shit MP3</a>
    <span class="sp"></span>
    <a class="lnk" href="#features">{d['nav'][0]}</a><a class="lnk" href="#install">{d['nav'][1]}</a><a class="lnk" href="#faq">{d['nav'][2]}</a>
    <div class="lang"><a href="{r}" class="{'on' if lang == 'ru' else ''}">RU</a><a href="{r}en/" class="{'on' if lang == 'en' else ''}">EN</a></div>
  </nav>
  <header class="hero">
    <div>
      <h1>{d['h1']}</h1>
      <p class="lead">{d['lead']}</p>
      <div class="btns">
        <a class="btn main" href="{REPO}/releases/latest">{DL}{d['dl']}</a>
        <a class="btn" href="{REPO}">{GH}{d['gh']}</a>
      </div>
      <p class="note">{d['note']}</p>
    </div>
    <img class="shot" src="{r}img/hero-{lang}.png" alt="{d['alt']}">
  </header>
  <h2 id="features">{d['feat_h']}</h2>
  <div class="grid">{feats}</div>
  <h2>{d['shots_h']}</h2>
  <div class="strip"><img src="{r}{d['store']}" alt="{d['alt']}" loading="lazy"></div>
  <h2 id="install">{d['inst_h']}</h2>
  <div class="steps">{steps}</div>
  <h2 id="faq">{d['faq_h']}</h2>
  {faq}
  <footer>
    <span>© Shit MP3 · <a href="{REPO}/blob/main/LICENSE">{d['foot'][0]}</a></span>
    <a href="{REPO}">GitHub</a>
    <a href="https://t.me/shitmp3">{d['foot'][1]}</a>
    <a href="https://web.tribute.tg/d/RVs">{d['foot'][2]}</a>
    <span>{d['foot'][3]}</span>
  </footer>
</div>
</body>
</html>
'''
    os.makedirs(os.path.dirname(d['path']) or '.', exist_ok=True)
    open(d['path'], 'w', encoding='utf-8').write(html)
open('.nojekyll', 'w').close()
print('ok')
