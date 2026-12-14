# Dungeon-entry reference screenshots

## Canonical reference set

- **Primary open-menu reference:** Вход в подземелье.jpg
- **Second open-menu example:** Вход в подземелье 2.jpg
- **Locked-menu example:** Вход в подземелье 3 (закрыто).jpg

All three original images are present in this directory, readable, and have been visually inspected. Each is a JPEG at **1220×2712 pixels**:

| File | Size | Visual role |
|---|---:|---|
| Вход в подземелье.jpg | 1,944,753 bytes | Open menu; primary canonical reference |
| Вход в подземелье 2.jpg | 2,183,918 bytes | Open menu; different dungeon/title/background/enemy portraits |
| Вход в подземелье 3 (закрыто).jpg | 1,679,184 bytes | Locked menu; dimmed encounter panel and ЗАКРЫТО control |

The primary image clearly shows the open ВХОД В СКЛЕП — СТУПЕНЬ 2 menu. The second image shows КРЫСИНЫЕ ТУННЕЛИ — СТУПЕНЬ 1. The third shows the locked ЗАТОПЛЕННЫЕ КАТАКОМБЫ menu. These provide useful variation in title, background, enemy/boss portraits and open/locked state.

**Important:** These are documentation/reference assets. The runtime matcher still uses compact templates derived from the earlier three 691×1536 samples. The new 1220×2712 images have not yet been incorporated into or regression-tested against the runtime matcher. Do not replace existing templates until that comparison is complete.

Keep original dimensions; do not resize, crop, recompress or annotate the source images. Do not put these screenshots in Android app assets or ship them in the APK.
