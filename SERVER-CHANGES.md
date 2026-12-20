# Server changes for tv.thecoxhome.com

The apps (Fire TV, phone, Roku) already understand these. Until the server has them, the apps
fall back to their own rules, so nothing breaks in between.

## 1. New endpoint: `GET /d/<token>/postseason`

Playoff and championship games for **today and tomorrow** (server's local date), so the apps can
put them right after the user's favorite teams in **Live sports** and **Upcoming**, even when the
TV guide just says "NFL Football: Bills at Chiefs".

### Response

```json
{
  "games": [
    {
      "league": "NFL",
      "matchup": "Buffalo Bills at Kansas City Chiefs",
      "round": "AFC Divisional Round",
      "start": 1768773600
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `league` | The app's league name: `NFL`, `NBA`, `WNBA`, `MLB`, `NHL`, `Soccer` (MLS), `College Football`, `College Basketball`, `College Baseball` |
| `matchup` | `"<away> at <home>"` (or `"A vs. B"` at a neutral site). Full team names (ESPN's `displayName`) are best: the apps match it to guide titles with their usual team matching (`sameGame`), which handles "Bills at Chiefs" vs "Buffalo Bills at Kansas City Chiefs" either way round. |
| `round` | Shown on the card, e.g. "AFC Divisional Round", "SEC Championship", "Sweet 16", "College World Series". Empty string is fine (the card then says "Postseason"). |
| `start` | Start time, epoch **seconds**. The apps only match a guide listing within 8 hours of it (so a regular-season meeting of the same teams isn't flagged). `0` = unknown (match on teams only). |

Return `{"games": []}` when there's nothing; any non-200 is treated the same as empty. The apps ask
every 10 minutes, so cache the result for ~10 minutes on the server.

### Which games to include

| League | Include |
|---|---|
| NFL | Wild Card, Divisional, Conference Championships, Super Bowl (not the Pro Bowl) |
| NBA / WNBA | Play-in tournament and playoffs, through the Finals |
| MLB | Wild Card Series through the World Series |
| NHL | Stanley Cup Playoffs and Final |
| Soccer | MLS Cup Playoffs and MLS Cup only |
| College Football | Conference championship games and College Football Playoff games (including CFP games played as bowls). **Not** other bowl games. |
| College Basketball | NCAA Tournament (First Four through the championship; men's and women's) and conference tournament games. Not the NIT/CBI. |
| College Baseball | NCAA tournament: regionals, super regionals, Men's College World Series |

### Suggested source: ESPN scoreboards

`https://site.api.espn.com/apis/site/v2/sports/<path>/scoreboard?dates=YYYYMMDD` for today and
tomorrow, with these paths (the same ones the apps use for team logos):

| League | Path | Extra query |
|---|---|---|
| NFL | `football/nfl` | |
| College Football | `football/college-football` | `groups=80` (FBS) |
| NBA | `basketball/nba` | |
| WNBA | `basketball/wnba` | |
| College Basketball | `basketball/mens-college-basketball`, `basketball/womens-college-basketball` | `groups=50` (all D-I), `limit=400` |
| MLB | `baseball/mlb` | |
| College Baseball | `baseball/college-baseball` | `limit=400` |
| NHL | `hockey/nhl` | |
| Soccer (MLS) | `soccer/usa.1` | |

For each event:

- **Postseason** when `event.season.type == 3`, **or** the first `competitions[0].notes[].headline`
  names a playoff, championship or tournament round (conference championship games and
  conference tournaments can be listed under the regular season, type 2; the headline says
  e.g. "SEC Championship" or "Big Ten Tournament - Quarterfinal").
- Exclude: Pro Bowl / All-Star games, and for college football any bowl whose headline doesn't
  say "College Football Playoff" (or "CFP").
- `matchup`: `competitions[0].competitors` — away team's `team.displayName` + " at " + home
  team's (use " vs. " when `competitions[0].neutralSite` is true).
- `round`: the notes headline if present, else `event.season.slug` made readable, else "".
- `start`: `event.date` (ISO 8601, UTC) as epoch seconds.

Check the field names against a live response before relying on them: ESPN doesn't document this
API and changes it now and then. If a league's request fails, skip that league for that refresh
rather than failing the whole response.

## 2. `/sports`: the new "College Baseball" league

The apps now have a **College Baseball** league (after MLB). Linked devices take the league from
the server's `/sports`, so the server's league rules (`coxstream.py` `LEAGUES` and its league
detection) need the same change as `Sports.kt` / `Groups.brs`:

- Add `"College Baseball"` to `LEAGUES`, right after `"MLB"`.
- Add `cws` and `mcws` to the college words.
- In league detection, after the College Basketball rule:
  `college and "baseball" in text -> "College Baseball"`.
- Don't take a pro nickname as MLB or NHL when the title or channel says college
  ("LSU Tigers at Arkansas" on SEC Network is college, not the Detroit Tigers):
  guard the MLB/NHL nickname checks with `not college`.

