# weizi_film_television_adouban

A lightweight Python service for Douban search/detail scraping, designed for integration with your media-center pages.

## Features
- Search suggestions by title/keyword
- Optional season keyword bias (e.g. "某剧 第2季")
- Fetch detail by Douban subject ID (title, year, intro, poster, genres, cast)

## Quick Start

```bash
cd E:/javaitems/weizi_film_television/weizi_film_television_adouban
python -m venv .venv
.venv/Scripts/activate
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 18080 --reload
```

## API
- `GET /health`
- `GET /search?keyword=你的关键词`
- `GET /detail/{douban_id}`

## Example

```bash
curl "http://127.0.0.1:18080/search?keyword=三体"
curl "http://127.0.0.1:18080/detail/26647087"
```

