from __future__ import annotations

import re
from typing import Any

import requests
from bs4 import BeautifulSoup
from fastapi import FastAPI, HTTPException, Query

app = FastAPI(title="weizi_film_television_adouban", version="1.0.0")

SESSION = requests.Session()
SESSION.headers.update(
    {
        "User-Agent": (
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            "AppleWebKit/537.36 (KHTML, like Gecko) "
            "Chrome/126.0.0.0 Safari/537.36"
        ),
        "Referer": "https://movie.douban.com/",
    }
)


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.get("/search")
def search(keyword: str = Query(..., min_length=1, max_length=100)) -> dict[str, Any]:
    url = "https://movie.douban.com/j/subject_suggest"
    try:
        resp = SESSION.get(url, params={"q": keyword}, timeout=10)
        resp.raise_for_status()
    except requests.RequestException as exc:
        raise HTTPException(status_code=502, detail=f"douban search failed: {exc}") from exc

    data = resp.json() if resp.text else []
    season_hint = extract_season(keyword)

    results = []
    for item in data:
        title = item.get("title") or ""
        result = {
            "douban_id": item.get("id"),
            "title": title,
            "sub_title": item.get("sub_title"),
            "year": item.get("year"),
            "img": item.get("img"),
            "type": item.get("type"),
            "url": item.get("url"),
            "score": score_by_hint(title, season_hint),
        }
        results.append(result)

    results.sort(key=lambda x: x["score"], reverse=True)
    return {"keyword": keyword, "count": len(results), "list": results}


@app.get("/detail/{douban_id}")
def detail(douban_id: str) -> dict[str, Any]:
    if not re.fullmatch(r"\d+", douban_id):
        raise HTTPException(status_code=400, detail="invalid douban id")

    url = f"https://movie.douban.com/subject/{douban_id}/"
    try:
        resp = SESSION.get(url, timeout=10)
        resp.raise_for_status()
    except requests.RequestException as exc:
        raise HTTPException(status_code=502, detail=f"douban detail failed: {exc}") from exc

    soup = BeautifulSoup(resp.text, "lxml")

    title = (soup.select_one("#content h1 span") or {}).get_text(strip=True) if soup.select_one("#content h1 span") else ""
    year_text = (soup.select_one("#content h1 .year") or {}).get_text(strip=True) if soup.select_one("#content h1 .year") else ""
    year = re.sub(r"[^0-9]", "", year_text)

    poster = ""
    poster_node = soup.select_one("#mainpic img")
    if poster_node and poster_node.has_attr("src"):
        poster = poster_node["src"]

    intro = ""
    intro_node = soup.select_one("#link-report-intra span[property='v:summary']") or soup.select_one("span[property='v:summary']")
    if intro_node:
        intro = re.sub(r"\s+", " ", intro_node.get_text(" ", strip=True)).strip()

    genres = [x.get_text(strip=True) for x in soup.select("span[property='v:genre']")]

    cast = []
    for a in soup.select("#info span.actor a"):
        name = a.get_text(strip=True)
        if name:
            cast.append(name)

    directors = []
    for a in soup.select("#info span a[rel='v:directedBy']"):
        name = a.get_text(strip=True)
        if name:
            directors.append(name)

    return {
        "douban_id": douban_id,
        "title": title,
        "year": year,
        "poster": poster,
        "intro": intro,
        "genres": genres,
        "directors": directors,
        "cast": cast,
        "source_url": url,
    }


def extract_season(keyword: str) -> int | None:
    m = re.search(r"第\s*(\d+)\s*季", keyword)
    if m:
        return int(m.group(1))
    return None


def score_by_hint(title: str, season_hint: int | None) -> int:
    if season_hint is None:
        return 0
    if f"第{season_hint}季" in title:
        return 10
    return 0

