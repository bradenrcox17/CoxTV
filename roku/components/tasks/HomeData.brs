' Home and Sports rails, team logos, live scores, local stations (by ZIP code) and the player's
' "Other live games". Part of DataService (runs on its task thread). Same rules as the phone
' app (GameData.kt, TeamLogos.kt, LocalStations.kt).

' ---------------------------------------------------------------- team logos (ESPN)

' ESPN sport/league paths whose team lists cover a league.
function logoSlugs(league as string) as object
    if league = "NFL" then return ["football/nfl"]
    if league = "College Football" then return ["football/college-football"]
    if league = "NBA" then return ["basketball/nba"]
    if league = "WNBA" then return ["basketball/wnba"]
    if league = "College Basketball" then return ["basketball/mens-college-basketball", "basketball/womens-college-basketball"]
    if league = "MLB" then return ["baseball/mlb"]
    if league = "College Baseball" then return ["football/college-football", "basketball/mens-college-basketball"]
    if league = "NHL" then return ["hockey/nhl"]
    if league = "Soccer" then return ["soccer/usa.1", "soccer/eng.1", "soccer/esp.1", "soccer/ita.1", "soccer/ger.1", "soccer/fra.1", "soccer/mex.1", "soccer/uefa.champions"]
    if league = "College Sports" then return ["football/college-football", "basketball/mens-college-basketball"]
    if league = "Football" then return ["football/nfl", "football/college-football"]
    if league = "Basketball" then return ["basketball/nba", "basketball/mens-college-basketball"]
    if league = "Baseball" then return ["baseball/mlb"]
    if league = "Hockey" then return ["hockey/nhl"]
    return []
end function

' The league whose logos a favorite-teams list uses.
function leagueForSport(sport as string) as string
    if sport = "nfl" then return "NFL"
    if sport = "nba" then return "NBA"
    if sport = "wnba" then return "WNBA"
    if sport = "mlb" then return "MLB"
    if sport = "nhl" then return "NHL"
    if sport = "soccer" then return "Soccer"
    if sport = "ncaaf" then return "College Football"
    return UCase(sport)
end function

' A team's logo, ring color and short name: { a: abbreviation, c: "0xRRGGBBFF", l: logo url }.
' Each league's list is downloaded once a week and kept in cachefs as a small index.
function findTeam(league as string, side as string) as dynamic
    if side = "" then return invalid
    ' Remembered per league and name (each card asks again on every refresh). A league whose
    ' list isn't loaded yet isn't remembered, so its logos appear once it is.
    if m.teamMemo = invalid then m.teamMemo = {}
    mk = league + "|" + side
    if m.teamMemo.DoesExist(mk) then return m.teamMemo[mk]
    found = lookupTeam(league, side)
    loaded = true
    for each slug in logoSlugs(league)
        if m.teamIdx = invalid or m.teamIdx[slug] = invalid then loaded = false
    end for
    if found <> invalid or loaded then m.teamMemo[mk] = found
    return found
end function

function lookupTeam(league as string, side as string) as dynamic
    keys = teamLookupKeys(side)
    for each slug in logoSlugs(league)
        idx = teamIndex(slug)
        if idx <> invalid then
            for each k in keys
                t = idx[k]
                if t <> invalid then return t
            end for
        end if
    end for
    return invalid
end function

' "University of Tennessee" -> also "tennessee"; "Michigan St." -> also "michiganstate".
function teamLookupKeys(side as string) as object
    name = cachedRegex("rank").ReplaceAll(side, "")
    words = []
    for each w in name.Split(" ")
        lw = LCase(w)
        if lw <> "university" and lw <> "college" and lw <> "of" and lw <> "the" and lw <> "" then words.Push(w)
    end for
    out = []
    seen = {}
    for each n in [name, words.Join(" ")]
        base = teamKey(n)
        if base <> "" then
            cands = [base]
            if Right(base, 2) = "st" then cands.Push(base + "ate")
            if Left(base, 2) = "st" and Left(base, 5) <> "state" then cands.Push("saint" + Mid(base, 3))
            for each k in cands
                if not seen.DoesExist(k) then
                    seen[k] = true
                    out.Push(k)
                end if
            end for
        end if
    end for
    return out
end function

function teamIndex(slug as string) as dynamic
    if m.teamIdx = invalid then m.teamIdx = {}
    if m.teamIdx.DoesExist(slug) then return m.teamIdx[slug]
    file = "cachefs:/teamidx-" + CreateObject("roRegex", "[^a-z0-9.]", "").ReplaceAll(slug, "_") + ".json"
    stamp = "teamsAt-" + slug
    fresh = fileExists(file) and nowSecs() - Val(regRead(stamp, "0")) < 7 * 86400
    idx = invalid
    if fresh then idx = ParseJson(readBigText(file))
    if type(idx) <> "roAssociativeArray" then
        ' Marked first: requests answered during the download (pumpRequests) must not start the
        ' same download again; they just get no logos for this league yet.
        m.teamIdx[slug] = invalid
        raw = "cachefs:/teams-raw-" + CreateObject("roRegex", "[^a-z0-9.]", "").ReplaceAll(slug, "_") + ".json"
        url = "https://site.api.espn.com/apis/site/v2/sports/" + slug + "/teams?limit=1000"
        if downloadToFile(url, raw) then
            idx = buildTeamIndex(ParseJson(readBigText(raw)), Instr(1, slug, "college") = 0)
            CreateObject("roFileSystem").Delete(raw)
            if idx <> invalid then
                WriteAsciiFile(file, FormatJson(idx))
                regWrite(stamp, nowSecs().ToStr())
            end if
        end if
        ' Offline: an old index is better than none.
        if idx = invalid and fileExists(file) then idx = ParseJson(readBigText(file))
    end if
    if type(idx) <> "roAssociativeArray" then idx = invalid
    m.teamIdx[slug] = idx ' remembered even when invalid, so a failed download isn't retried every call
    return idx
end function

' A whole file as a string through roByteArray, which copes with files of a megabyte or more
' (ESPN's college team list) where ReadAsciiFile may not.
function readBigText(path as string) as string
    ba = CreateObject("roByteArray")
    if not ba.ReadFile(path) then return ""
    return ba.ToAsciiString()
end function

function buildTeamIndex(data as dynamic, pro as boolean) as dynamic
    if type(data) <> "roAssociativeArray" or type(data.sports) <> "roArray" or data.sports.Count() = 0 then return invalid
    leagues = data.sports[0].leagues
    if type(leagues) <> "roArray" or leagues.Count() = 0 or type(leagues[0].teams) <> "roArray" then return invalid
    idx = {}
    weak = {}
    for each wrap in leagues[0].teams
        t = wrap.team
        if type(t) = "roAssociativeArray" then
            logo = ""
            dark = ""
            if type(t.logos) = "roArray" then
                for each l in t.logos
                    if l.href <> invalid then
                        isDark = false
                        if type(l.rel) = "roArray" then
                            for each r in l.rel
                                if r = "dark" then isDark = true
                            end for
                        end if
                        if isDark and dark = "" then dark = l.href
                        if not isDark and logo = "" then logo = l.href
                    end if
                end for
            end if
            if dark <> "" then logo = dark
            info = { a: strOr(t.abbreviation, ""), c: ringColor(strOr(t.color, ""), strOr(t.alternateColor, "")), l: logo }
            display = strOr(t.displayName, "")
            location = strOr(t.location, "")
            nick = strOr(t.name, "")
            addTeamKey(idx, weak, teamKey(display), info, true)
            addTeamKey(idx, weak, teamKey(location + " " + nick), info, true)
            addTeamKey(idx, weak, teamKey(location), info, false)
            addTeamKey(idx, weak, teamKey(strOr(t.shortDisplayName, "")), info, false)
            addTeamKey(idx, weak, teamKey(strOr(t.nickname, "")), info, false)
            ' Pro titles often use just the nickname ("Braves"); in college those repeat (dozens of "Tigers").
            if pro then
                addTeamKey(idx, weak, teamKey(nick), info, false)
                addTeamKey(idx, weak, teamKey(info.a), info, false)
            end if
        end if
    end for
    return idx
end function

sub addTeamKey(idx as object, weak as object, key as string, info as object, strong as boolean)
    if Len(key) < 2 then return
    if not idx.DoesExist(key) or (strong and weak.DoesExist(key)) then
        idx[key] = info
        if strong then weak.Delete(key) else weak[key] = true
    end if
end sub

function strOr(v as dynamic, fallback as string) as string
    if v = invalid or GetInterface(v, "ifString") = invalid then return fallback
    return v
end function

' The team color that stands out on the dark logo disc: its main color, else its alternate.
function ringColor(main as string, alt as string) as string
    for each hex in [main, alt]
        if Len(hex) = 6 then
            r = Val(Mid(hex, 1, 2), 16)
            g = Val(Mid(hex, 3, 2), 16)
            b = Val(Mid(hex, 5, 2), 16)
            if (0.299 * r + 0.587 * g + 0.114 * b) / 255 > 0.25 then return "0x" + UCase(hex) + "FF"
        end if
    end for
    if Len(main) = 6 then return "0x" + UCase(main) + "FF"
    return "0xA3A3A8FF"
end function

' ---------------------------------------------------------------- games: same game, scores

' "Florida St." and "Florida State" are the same school.
function normTeamKey(name as string) as string
    k = teamKey(name)
    if Right(k, 2) = "st" and Len(k) > 4 then k = k + "ate"
    return k
end function

function sameTeamName(a as string, b as string) as boolean
    if normTeamKey(a) = normTeamKey(b) then return true
    return teamMatches({ key: teamKey(a), display: a }, b)
end function

' Whether two titles are the same game, however each channel writes it
' ("Broncos @ Steelers" = "Denver Broncos at Pittsburgh Steelers"; "Florida" isn't "Florida State").
function sameGameTitle(a as string, b as string) as boolean
    if a = b then return true
    if m.sameMemo = invalid or m.sameMemo.Count() > 5000 then
        m.sameMemo = {}
        m.sameMemo.SetModeCaseSensitive()
    end if
    k = a + chr(1) + b
    hit = m.sameMemo[k]
    if hit <> invalid then return hit
    result = compareGameTitles(a, b)
    m.sameMemo[k] = result
    return result
end function

function compareGameTitles(a as string, b as string) as boolean
    x = teamSides(a)
    y = teamSides(b)
    if x.Count() <> 2 or y.Count() <> 2 then return false
    if sameTeamName(x[0], y[0]) and sameTeamName(x[1], y[1]) then return true
    return sameTeamName(x[0], y[1]) and sameTeamName(x[1], y[0])
end function

' Just the numbers of a score, in the order of [sides]: "Florida 10 - Florida St. 3" with sides
' [Florida State, Florida] gives "3-10". "" when the score can't be read.
function scoreForSides(raw as dynamic, sides as object) as string
    if raw = invalid or GetInterface(raw, "ifString") = invalid then return ""
    text = raw.Trim()
    dash = chr(8211)
    bare = CreateObject("roRegex", "^(\d+)\s*[-" + dash + "]\s*(\d+)$", "")
    mb = bare.Match(text)
    if mb.Count() = 3 then return mb[1] + dash + mb[2]
    full = CreateObject("roRegex", "^(.*?)\s+(\d+)\s*[-" + dash + "]\s*(.*?)\s+(\d+)$", "")
    mf = full.Match(text)
    if mf.Count() <> 5 then return ""
    if sides.Count() = 2 then
        first = normTeamKey(sides[0])
        if keyCloseness(first, normTeamKey(mf[3])) > keyCloseness(first, normTeamKey(mf[1])) then return mf[4] + dash + mf[2]
    end if
    return mf[2] + dash + mf[4]
end function

function keyCloseness(a as string, b as string) as float
    p = 0
    n = Len(a)
    if Len(b) < n then n = Len(b)
    while p < n and Mid(a, p + 1, 1) = Mid(b, p + 1, 1)
        p = p + 1
    end while
    d = Len(a) - Len(b)
    if d < 0 then d = -d
    return p - 0.1 * d
end function

' Live college football games from the server with their score and clock: [{ title, score, status, key }].
function liveScores() as object
    out = []
    for each r in cfbGames()
        if r.live then
            status = []
            for each f in [r.game.period, r.game.clock]
                if f <> invalid and GetInterface(f, "ifString") <> invalid and f <> "" then status.Push(f)
            end for
            out.Push({ title: strOr(r.game.matchup, ""), score: r.game.score, status: status.Join(" "), key: r.key })
        end if
    end for
    return out
end function

function scoreFor(title as string, scores as object) as dynamic
    for each s in scores
        if sameGameTitle(s.title, title) then return s
    end for
    return invalid
end function

' ---------------------------------------------------------------- local stations (ZIP code)

' Networks in the order they're listed, with how channel names and groups spell them.
function localNetworks() as object
    return [
        ["ABC", "\bABC\b"], ["CBS", "\bCBS\b"], ["NBC", "\bNBC\b"], ["FOX", "\bFOX\b"], ["CW", "\bCW\b"],
        ["PBS", "\bPBS\b"], ["MyNetworkTV", "\b(MY\s?NETWORK|MYNET|MNT)\b"], ["ION", "\bION\b"],
        ["Univision", "\bUNIVISION\b"], ["Telemundo", "\bTELEMUNDO\b"]
    ]
end function

' { lat, lon, city, state } for a ZIP code, from the bundled table, or invalid.
function zipPlace(zip as string) as dynamic
    zip = zip.Trim()
    if Len(zip) <> 5 then return invalid
    ' Split by the first 3 digits (a few KB each): one big file is too much for ReadAsciiFile on a Roku.
    text = ReadAsciiFile("pkg:/data/zips/" + Left(zip, 3) + ".csv")
    p = Instr(1, text, chr(10) + zip + ",")
    if p = 0 then
        print "CoxTV: ZIP "; zip; " not in the table ("; Len(text); " bytes read)"
        return invalid
    end if
    e = Instr(p + 1, text, chr(10))
    f = Mid(text, p + 1, e - p - 1).Split(",")
    if f.Count() < 5 then return invalid
    return { lat: Val(f[1]), lon: Val(f[2]), city: f[3], state: f[4] }
end function

function distanceMiles(lat1 as float, lon1 as float, lat2 as float, lon2 as float) as float
    rad = 3.14159265 / 180
    dLat = (lat2 - lat1) * rad
    dLon = (lon2 - lon1) * rad
    h = Sin(dLat / 2) * Sin(dLat / 2) + Cos(lat1 * rad) * Cos(lat2 * rad) * Sin(dLon / 2) * Sin(dLon / 2)
    if h >= 1 then return 12436
    s = Sqr(h)
    return 2 * 3958.8 * Atn(s / Sqr(1 - s * s)) ' 2r * asin(sqrt(h))
end function

' The city in a local channel's name ("TN | Knoxville ABC 6 WATE"), nearest home when a name
' is shared by several places: { city, state, miles } or invalid.
function channelCity(name as string, home as object, cityFiles as object) as dynamic
    noise = { usa: 1, us: 1, local: 1, hd: 1, fhd: 1, uhd: 1, sd: 1, "4k": 1, tv: 1, dt: 1, channel: 1, news: 1, the: 1, abc: 1, cbs: 1, nbc: 1, fox: 1, cw: 1, pbs: 1, ion: 1, mnt: 1, mynet: 1, my: 1, network: 1, univision: 1, telemundo: 1, east: 1, west: 1, backup: 1, raw: 1 }
    callSign = CreateObject("roRegex", "^[KW][A-Z]{2,3}(-?(TV|DT|CD|LD|HD))?$", "")
    states = "AL AK AZ AR CA CO CT DE DC FL GA HI ID IL IN IA KS KY LA ME MD MA MI MN MS MO MT NE NV NH NJ NM NY NC ND OH OK OR PA RI SC SD TN TX UT VT VA WA WV WI WY"
    words = []
    state = ""
    for each w in CreateObject("roRegex", "[^A-Za-z0-9.']+", "").Split(CreateObject("roRegex", "\([^)]*\)", "").ReplaceAll(name, " "))
        u = UCase(w)
        if w <> "" and not noise.DoesExist(LCase(w)) and not callSign.IsMatch(u) and CreateObject("roRegex", "[A-Za-z]", "").IsMatch(w) then
            if Len(u) = 2 and Instr(1, states, u) > 0 then state = u ' "TN | Knoxville"
            words.Push(w)
        end if
    end for
    ' Longest run of words that names a city ("Johnson City", "Salt Lake City").
    for n = 3 to 1 step -1
        for i = 0 to words.Count() - n
            parts = []
            for j = i to i + n - 1
                parts.Push(words[j])
            end for
            key = teamKey(parts.Join(" "))
            ' Cities are split by first letter; each file is read once per pick.
            letter = Left(key, 1)
            if not cityFiles.DoesExist(letter) then cityFiles[letter] = ReadAsciiFile("pkg:/data/cities/" + letter + ".csv")
            cities = cityFiles[letter]
            best = invalid
            anyBest = invalid
            hit = Instr(1, cities, chr(10) + key + ",")
            while hit > 0
                e = Instr(hit + 1, cities, chr(10))
                if e = 0 then exit while
                f = Mid(cities, hit + 1, e - hit - 1).Split(",")
                if f.Count() >= 5 then
                    miles = distanceMiles(home.lat, home.lon, Val(f[2]), Val(f[3]))
                    place = { city: f[4], state: f[1], miles: miles }
                    if (state = "" or f[1] = state) and (best = invalid or miles < best.miles) then best = place
                    if anyBest = invalid or miles < anyBest.miles then anyBest = place
                end if
                hit = Instr(e, cities, chr(10) + key + ",")
            end while
            ' A word that only looked like a state ("IN", "OK") doesn't lose the station.
            if best = invalid then best = anyBest
            if best <> invalid then return best
        end for
    end for
    return invalid
end function

' Your station per network (nearest within 100 miles): [{ network, i, city, miles }], cached
' until the ZIP code or the channel list changes.
function localStations() as object
    zip = regRead("zip")
    pl = m.pl
    stamp = zip + "|" + pl.names.Count().ToStr() + "|" + regRead("hidden")
    if m.localsStamp = stamp and m.locals <> invalid then return m.locals
    out = []
    home = zipPlace(zip)
    if home <> invalid then
        cityFiles = {}
        nets = localNetworks()
        for each pair in nets
            pair.Push(CreateObject("roRegex", pair[1], ""))
        end for
        best = {}
        for each s in allShown()
            group = pl.groupNames[pl.grp[s]]
            if isLocalGroup(group) then
                text = UCase(group + " " + pl.names[s])
                net = ""
                for each pair in nets
                    if net = "" and pair[2].IsMatch(text) then net = pair[0]
                end for
                if net <> "" then
                    place = channelCity(pl.names[s], home, cityFiles)
                    if place <> invalid and place.miles <= 100 then
                        cur = best[net]
                        if cur = invalid or place.miles < cur.miles then best[net] = { network: net, i: s, city: place.city + ", " + place.state, miles: place.miles }
                    end if
                end if
            end if
        end for
        for each pair in nets
            if best[pair[0]] <> invalid then out.Push(best[pair[0]])
        end for
    end if
    m.locals = out
    m.localsStamp = stamp
    return out
end function

function zipInfo() as object
    zip = regRead("zip")
    place = ""
    p = zipPlace(zip)
    if p <> invalid then place = p.city + ", " + p.state
    pl = m.pl
    locals = []
    for each s in localStations()
        miles = Int(s.miles + 0.5)
        locals.Push({ network: s.network, name: pl.names[s.i], city: s.city, miles: miles })
    end for
    return { zip: zip, place: place, locals: locals }
end function

' ---------------------------------------------------------------- rails

' Live games as the app shows them: on your local stations where their guide shows the same
' game, each game once (on your station or the channel the server chose), your teams first.
function shownGames() as object
    pl = m.pl
    now = nowSecs()
    teams = favoriteTeams()
    locals = localStations()
    localSet = {}
    airing = []
    for each s in locals
        localSet[s.i.ToStr()] = true
        p = currentProgram(pl.tvg[s.i], now)
        if p <> invalid then airing.Push({ i: s.i, title: p[2] })
    end for
    preferred = {}
    for each k in localSet
        preferred[k] = true
    end for
    for each r in cfbGames()
        i = pl.keyIndex[r.key]
        if i <> invalid then preferred[i.ToStr()] = true
    end for
    out = []
    for each g in sportsList()
        p = currentProgram(pl.tvg[g.i], now)
        desc = ""
        start = now
        if p <> invalid then
            start = p[0]
            if p.Count() > 3 and GetInterface(p[3], "ifString") <> invalid then desc = p[3]
        end if
        game = { i: g.i, title: g.title, league: g.league, mine: isMyTeamGame(g.title, g.league, teams), post: postseasonLabel(g.title, desc, g.league, start) }
        for each a in airing
            if sameGameTitle(a.title, game.title) then game.i = a.i
        end for
        dup = -1
        for j = 0 to out.Count() - 1
            if out[j].i = game.i or sameGameTitle(out[j].title, game.title) then
                dup = j
                exit for
            end if
        end for
        if dup < 0 then
            out.Push(game)
        else
            if game.mine then out[dup].mine = true
            if out[dup].post = "" or (out[dup].post = "Postseason" and game.post <> "") then out[dup].post = game.post
            if not preferred.DoesExist(out[dup].i.ToStr()) and preferred.DoesExist(game.i.ToStr()) then
                out[dup].i = game.i
                out[dup].title = game.title
            end if
        end if
    end for
    ' Your teams' games, then playoff and championship games, then the rest (each in league order).
    mine = []
    post = []
    rest = []
    for each g in out
        if g.mine then
            mine.Push(g)
        else if g.post <> "" then
            post.Push(g)
        else
            rest.Push(g)
        end if
    end for
    mine.Append(post)
    mine.Append(rest)
    return mine
end function

' "AFC Divisional Round" (from the server's list) or "Postseason" (from the guide's words) for a
' playoff or championship game, else "". Same rules as the Android apps (Postseason.kt).
function postseasonLabel(title as string, desc as string, league as string, start as integer) as string
    for each g in postseasonList()
        near = g.start = 0 or start = 0 or Abs(g.start - start) < 8 * 3600
        if near and sameGameTitle(g.matchup, title) then
            if g.round <> "" then return g.round
            return "Postseason"
        end if
    end for
    if isPostseasonText(title, desc, league) then return "Postseason"
    return ""
end function

' A channel row in the channel-list format (see appendContentRows).
function railRow(i as integer, nowTitle as string, nowStart as integer, nowEnd as integer) as object
    pl = m.pl
    favs = favoriteSet()
    return [pl.keys[i], pl.names[i], pl.urls[i], pl.logos[i], pl.groupNames[pl.grp[i]], pl.nums[i], favs.DoesExist(pl.keys[i]), nowTitle, nowStart, nowEnd]
end function

function favoriteSet() as object
    raw = regRead("favorites")
    if m.favSet <> invalid and m.favSetRaw = raw then return m.favSet
    favs = {}
    for each k in favKeys()
        favs[k] = true
    end for
    m.favSet = favs
    m.favSetRaw = raw
    return favs
end function

' Both teams for a game card: [{ name, a, c, l }, ...], or [] when the title names no two teams.
function gameTeams(title as string, league as string) as object
    out = []
    for each side in teamSides(title)
        t = findTeam(league, side)
        if t = invalid then t = { a: "", c: "0xA3A3A8FF", l: "" }
        abbr = t.a
        if abbr = "" then abbr = initials(side)
        out.Push({ name: side, a: abbr, c: t.c, l: t.l })
    end for
    return out
end function

' The live game cards, reused for 30 seconds (Home, Sports and the player all ask for them)
' unless favorites, teams, hidden channels, the ZIP code, the channels or the guide change.
function gameCards() as object
    stamp = regRead("favorites") + "|" + regRead("teams") + "|" + regRead("hidden") + "|" + regRead("zip") + "|" + m.pl.names.Count().ToStr() + "|" + m.bus.epgVersion.ToStr()
    now = nowSecs()
    if m.cardsCache <> invalid and m.cardsStamp = stamp and now - m.cardsAt < 30 then return m.cardsCache
    cards = buildGameCards()
    m.cardsCache = cards
    m.cardsStamp = stamp
    m.cardsAt = now
    return cards
end function

function buildGameCards() as object
    pl = m.pl
    scores = liveScores()
    now = nowSecs()
    cards = []
    for each g in shownGames()
        sc = scoreFor(g.title, scores)
        sides = teamSides(g.title)
        score = ""
        status = g.league
        if sc <> invalid then
            score = scoreForSides(sc.score, sides)
            if sc.status <> "" then status = sc.status
        end if
        p = currentProgram(pl.tvg[g.i], now)
        s0 = 0
        e0 = 0
        if p <> invalid then
            s0 = p[0]
            e0 = p[1]
        end if
        cards.Push({ kind: "game", title: g.title, league: g.league, mine: g.mine, post: g.post, score: score, status: status,
                     teams: gameTeams(g.title, g.league), chLogo: pl.logos[g.i], chName: pl.names[g.i],
                     row: railRow(g.i, g.title, s0, e0) })
    end for
    return cards
end function

' ---------------------------------------------------------------- upcoming

' Home's "Upcoming": games starting in the next 15 minutes. Your teams' games first (any sport),
' then playoff and championship games, then NFL/NBA/MLB/NHL and college football games with a
' Power 4 team. Same rules as the
' Android apps (Upcoming.kt). Reused until the next minute unless the same things as
' gameCards() change.
function soonCards() as object
    now = nowSecs()
    stamp = regRead("favorites") + "|" + regRead("teams") + "|" + regRead("hidden") + "|" + regRead("zip") + "|" + m.pl.names.Count().ToStr() + "|" + m.bus.epgVersion.ToStr()
    minute = Int(now / 60)
    if m.soonCache <> invalid and m.soonStamp = stamp and m.soonMinute = minute then return m.soonCache
    cards = buildSoonCards(now)
    m.soonCache = cards
    m.soonStamp = stamp
    m.soonMinute = minute
    return cards
end function

function buildSoonCards(now as integer) as object
    pl = m.pl
    untilT = now + 15 * 60
    hidden = hiddenSet()
    teams = favoriteTeams()
    initSportsRules()
    localSet = {}
    for each st in localStations()
        localSet[st.i.ToStr()] = true
    end for
    ' Candidates in order of which copy to list: your local station (0, as Live sports does),
    ' a league's own channel (1), any other channel (2). Other cities' locals never list a pro game.
    ranks = [[], [], []]
    taken = {}
    for each tvgId in m.epg
        members = pl.tvgIndex[tvgId]
        if members <> invalid then
            for each p in m.epg[tvgId]
                if p[0] >= untilT then exit for
                if p[0] >= now then
                    s = pl.shown[members[0]]
                    group = pl.groupNames[pl.grp[s]]
                    if not hidden.DoesExist(s.ToStr()) and isUsChannel(pl.names[s], group) then
                        title = p[2]
                        chText = pl.names[s] + " " + group
                        if isGame(title, chText) and not isMultiGame(title) then
                            league = leagueOf(title, chText)
                            mine = isMyTeamGame(title, league, teams)
                            desc = ""
                            if p.Count() > 3 and GetInterface(p[3], "ifString") <> invalid then desc = p[3]
                            post = postseasonLabel(title, desc, league, p[0])
                            if isUpcomingOfInterest(title, league, mine, post <> "") then
                                rank = 2
                                if localSet.DoesExist(s.ToStr()) then
                                    rank = 0
                                else if isProLeague(league) and isLocalGroup(group) then
                                    rank = -1 ' NFL/NBA/MLB/NHL: never another city's local station
                                else if isProLeague(league) and isDedicatedChannel(pl.names[s], group) then
                                    rank = 1
                                end if
                                if rank >= 0 then
                                    ranks[rank].Push({ i: s, title: title, league: league, start: p[0], mine: mine, post: post })
                                    taken[s.ToStr()] = true
                                end if
                            end if
                        end if
                    end if
                end if
            end for
        end if
    end for
    ' Your local station showing one of these games, college or pro: "Georgia at Alabama" on CBS
    ' isn't a game by its title alone (CBS isn't a sports channel), so match it to the games found
    ' above. Same as Live sports (shownGames).
    for each st in localStations()
        if not taken.DoesExist(st.i.ToStr()) and pl.tvg[st.i] <> "" then
            lst = m.epg[pl.tvg[st.i]]
            if lst <> invalid then
                for each p in lst
                    if p[0] >= untilT then exit for
                    if p[0] >= now then
                        match = invalid
                        for r = 0 to 2
                            for each c in ranks[r]
                                if match = invalid and sameGameTitle(c.title, p[2]) then match = c
                            end for
                        end for
                        if match <> invalid then
                            ranks[0].Push({ i: st.i, title: p[2], league: match.league, start: p[0], mine: match.mine, post: match.post })
                        end if
                    end if
                end for
            end if
        end if
    end for
    live = sportsList()
    out = []
    for r = 0 to 2
        for each c in ranks[r]
            isLive = false
            for each g in live
                if not isLive and (sameGameTitle(g.title, c.title) or gameKey(g.title) = gameKey(c.title)) then isLive = true
            end for
            if not isLive then
                dup = -1
                for j = 0 to out.Count() - 1
                    if dup < 0 and ((out[j].i = c.i and out[j].start = c.start) or sameGameTitle(out[j].title, c.title) or gameKey(out[j].title) = gameKey(c.title)) then dup = j
                end for
                if dup < 0 then
                    out.Push(c)
                else
                    if c.mine then out[dup].mine = true
                    if out[dup].post = "" or (out[dup].post = "Postseason" and c.post <> "") then out[dup].post = c.post
                end if
            end if
        end for
    end for
    ' Your teams first, then playoff and championship games, then by start time, league and title.
    for each c in out
        mineKey = "2"
        if c.post <> "" then mineKey = "1"
        if c.mine then mineKey = "0"
        c.sort = mineKey + Right("0000000000" + c.start.ToStr(), 10) + newGame(c.i, c.title, c.league, 0).sort
    end for
    out.SortBy("sort")
    cards = []
    for each c in out
        if cards.Count() < 20 then
            mins = Int((c.start - now + 59) / 60)
            when = "Starting now"
            if mins > 1 then when = "In " + mins.ToStr() + " min"
            status = when + " " + chr(183) + " " + fmtClock(c.start) + " " + chr(183) + " " + pl.names[c.i]
            cards.Push({ kind: "upcoming", title: c.title, status: status, teams: gameTeams(c.title, c.league), mine: c.mine, post: c.post,
                         chLogo: pl.logos[c.i], chName: pl.names[c.i], row: railRow(c.i, c.title, 0, 0) })
        end if
    end for
    return cards
end function

' Whether a game belongs in "Upcoming": your teams, playoff and championship games, the big pro
' leagues, Power 4 college football. (College basketball and baseball: your teams and the postseason.)
function isUpcomingOfInterest(title as string, league as string, mine as boolean, post as boolean) as boolean
    if mine or post or isProLeague(league) then return true
    return league = "College Football" and isPower4Game(title)
end function

function isPower4Game(title as string) as boolean
    for each side in teamSides(title)
        if isPower4School(side) then return true
    end for
    return false
end function

' The Power 4 conferences' football schools (SEC, Big Ten, Big 12, ACC; 2026 membership) and
' Notre Dame. A title that adds a word like "State" or "North" means another school.
function isPower4School(side as string) as boolean
    if m.p4Names = invalid then
        m.p4Names = []
        for each n in ["Alabama", "Arkansas", "Auburn", "Florida", "Georgia", "Kentucky", "LSU", "Louisiana State", "Mississippi State", "Missouri", "Oklahoma", "Ole Miss", "Mississippi", "South Carolina", "Tennessee", "Texas", "Texas A&M", "Vanderbilt", "Illinois", "Indiana", "Iowa", "Maryland", "Michigan", "Michigan State", "Minnesota", "Nebraska", "Northwestern", "Ohio State", "Oregon", "Penn State", "Purdue", "Rutgers", "UCLA", "USC", "Southern California", "Washington", "Wisconsin", "Arizona", "Arizona State", "Baylor", "BYU", "Brigham Young", "Cincinnati", "Colorado", "Houston", "Iowa State", "Kansas", "Kansas State", "Oklahoma State", "TCU", "Texas Christian", "Texas Tech", "UCF", "Central Florida", "Utah", "West Virginia", "Boston College", "California", "Cal", "Clemson", "Duke", "Florida State", "Georgia Tech", "Louisville", "Miami", "NC State", "North Carolina State", "North Carolina", "Pittsburgh", "Pitt", "SMU", "Southern Methodist", "Stanford", "Syracuse", "Virginia", "Virginia Tech", "Wake Forest", "Notre Dame"]
            m.p4Names.Push(p4Words(n))
        end for
        m.p4Other = {}
        for each w in ["state", "tech", "a&m", "am", "international", "southern", "northern", "eastern", "western", "central", "christian", "poly", "atlantic", "north", "south", "east", "west", "coastal", "george", "pine", "city", "methodist", "redhawks", "valley", "upstate"]
            m.p4Other[w] = true
        end for
    end if
    s = p4Words(side)
    if s.Count() = 0 then return false
    for each t in m.p4Names
        ok = true
        for each w in t
            if not s.DoesExist(w) then ok = false
        end for
        if ok then
            for each w in s
                if not t.DoesExist(w) and m.p4Other.DoesExist(w) then ok = false
            end for
            if ok then return true
        end if
    end for
    return false
end function

' A school name's words, with "St." read as State.
function p4Words(s as string) as object
    out = {}
    for each w in teamWords(s)
        if w = "st" then out["state"] = true else out[w] = true
    end for
    return out
end function

function homeData() as object
    pl = m.pl
    now = nowSecs()
    games = gameCards()
    ' What's on your favorite channels (else the ones you watched last).
    favTitle = "Live on your favorites"
    idxs = shownFor(favKeys())
    if idxs.Count() = 0 then
        favTitle = "Recently watched"
        idxs = shownFor(recentKeys())
    end if
    favs = []
    for each i in idxs
        if favs.Count() < 24 then
            p = currentProgram(pl.tvg[i], now)
            title = pl.names[i]
            s0 = 0
            e0 = 0
            if p <> invalid then
                title = p[2]
                s0 = p[0]
                e0 = p[1]
            end if
            favs.Push({ kind: "channel", title: title, chLogo: pl.logos[i], chName: pl.names[i], start: s0, endt: e0, row: railRow(i, title, s0, e0) })
        end if
    end for
    upcoming = []
    myNext = []
    if games.Count() = 0 then
        for each r in cfbGames()
            if not r.live then
                g = r.game
                status = []
                for each f in [g.kickoff, g.channel_name]
                    if f <> invalid and GetInterface(f, "ifString") <> invalid and f <> "" then status.Push(f)
                end for
                card = { kind: "upcoming", title: strOr(g.matchup, ""), status: status.Join(" - "), teams: gameTeams(strOr(g.matchup, ""), "College Football"), key: r.key, mine: r.mine }
                i = pl.keyIndex[r.key]
                if i <> invalid then card.row = railRow(i, card.title, 0, 0)
                if r.mine and myNext.Count() < 6 then myNext.Push(card)
                if upcoming.Count() < 12 then upcoming.Push(card)
            end if
        end for
    end if
    cats = []
    counts = {}
    counts.SetModeCaseSensitive()
    for each c in m.bus.categories
        counts[c.name] = c.count
    end for
    for each k in categoryOrder()
        if isBuiltInCategory(k) or counts.DoesExist(k) then cats.Push({ kind: "category", key: k, title: categoryLabel(k) })
    end for
    return { games: games, soon: soonCards(), favs: favs, favTitle: favTitle, upcoming: upcoming, myNext: myNext, cats: cats }
end function

' Sports: live games by league (your teams' games first, then playoffs and championships), and your teams.
function sportsData() as object
    games = gameCards()
    leagues = []
    byLeague = {}
    byLeague.SetModeCaseSensitive()
    mine = []
    post = []
    for each c in games
        if c.mine then
            mine.Push(c)
        else if c.post <> invalid and c.post <> "" then
            post.Push(c)
        else
            if not byLeague.DoesExist(c.league) then
                byLeague[c.league] = []
                leagues.Push(c.league)
            end if
            byLeague[c.league].Push(c)
        end if
    end for
    rows = []
    if mine.Count() > 0 then rows.Push({ title: "Your teams", cards: mine })
    if post.Count() > 0 then rows.Push({ title: "Playoffs & championships", cards: post })
    for each l in sportsLeagues()
        if byLeague.DoesExist(l) then rows.Push({ title: l, cards: byLeague[l] })
    end for
    for each l in leagues
        known = false
        for each k in sportsLeagues()
            if k = l then known = true
        end for
        if not known then rows.Push({ title: l, cards: byLeague[l] })
    end for
    teams = []
    fav = favoriteTeams()
    for each sport in fav
        if type(fav[sport]) = "roArray" then
            for each t in fav[sport]
                info = findTeam(leagueForSport(sport), strOr(t.display, ""))
                if info = invalid then info = { a: initials(strOr(t.display, "")), c: "0xA3A3A8FF", l: "" }
                if info.a = "" then info.a = initials(strOr(t.display, ""))
                teams.Push({ kind: "team", title: strOr(t.display, ""), teams: [{ name: strOr(t.display, ""), a: info.a, c: info.c, l: info.l }] })
            end for
        end if
    end for
    return { rows: rows, teams: teams }
end function
