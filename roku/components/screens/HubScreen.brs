sub init()
    m.rows = m.top.findNode("rows")
    m.clock = m.top.findNode("clock")
    m.message = m.top.findNode("message")
    m.hint = m.top.findNode("hint")
    m.refreshTimer = m.top.findNode("refreshTimer")
    m.clockTimer = m.top.findNode("clockTimer")
    m.rows.rowLabelFont = coxFont("bold", 32)

    m.mode = "home"
    m.navLabels = ["Home", "Guide", "Sports", "Channels", "Search", "Settings"]
    m.navIndex = 0
    m.reply = invalid
    m.rowKinds = []
    m.firstShow = true

    m.rows.observeField("rowItemSelected", "onCardSelected")
    m.refreshTimer.observeField("fire", "reload")
    m.clockTimer.observeField("fire", "updateClock")
    m.top.observeField("params", "onParams")
    m.top.observeField("active", "onActive")
    m.top.observeField("closed", "onClosed")
    bus = m.global.bus
    bus.observeFieldScoped("playlistState", "onState")
    bus.observeFieldScoped("epgVersion", "reload")
    bus.observeFieldScoped("prefsVersion", "reload")
    bus.observeFieldScoped("status", "onState")
    updateClock()
    m.clockTimer.control = "start"
    m.refreshTimer.control = "start"
end sub

sub onParams()
    p = m.top.params
    m.mode = "home"
    if p <> invalid and p.mode <> invalid then
        if p.mode = "sports" then m.mode = "sports"
    end if
    if m.mode = "sports" then m.navIndex = 2 else m.navIndex = 0
    onState()
end sub

sub onActive()
    if not m.top.active then return
    reload()
    if m.rows.content <> invalid then m.rows.setFocus(true) else m.top.setFocus(true)
end sub

sub onClosed()
    bus = m.global.bus
    bus.unobserveFieldScoped("playlistState")
    bus.unobserveFieldScoped("epgVersion")
    bus.unobserveFieldScoped("prefsVersion")
    bus.unobserveFieldScoped("status")
    m.refreshTimer.control = "stop"
    m.clockTimer.control = "stop"
end sub

sub updateClock()
    m.clock.text = fmtClock(nowSecs())
end sub

' ---------------------------------------------------------------- top bar (row 0)

' The top bar as cards; the page you're on is the white one.
function navCards() as object
    out = []
    for each label in m.navLabels
        current = (label = "Home" and m.mode = "home") or (label = "Sports" and m.mode = "sports")
        out.Push({ kind: "nav", key: label, title: label, mine: current })
    end for
    return out
end function

sub openNav(label as string)
    if label = "Home" and m.mode <> "home" then
        m.top.navigate = { action: "replace", screen: "HubScreen", params: { mode: "home" } }
    else if label = "Sports" and m.mode <> "sports" then
        m.top.navigate = { action: "replace", screen: "HubScreen", params: { mode: "sports" } }
    else if label = "Guide" then
        m.top.navigate = { action: "push", screen: "GuideScreen", params: { category: "__all__" } }
    else if label = "Channels" then
        m.top.navigate = { action: "push", screen: "ChannelsScreen", params: {} }
    else if label = "Search" then
        m.top.navigate = { action: "push", screen: "SearchScreen" }
    else if label = "Settings" then
        m.top.navigate = { action: "push", screen: "SetupScreen", params: { firstRun: false } }
    end if
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    ' Back from anywhere below goes to the top bar; Back on the top bar leaves as usual.
    if key = "back" and m.rows.isInFocusChain() then
        f = m.rows.rowItemFocused
        if type(f) = "roArray" and f.Count() = 2 and f[0] > 0 then
            m.rows.jumpToRowItem = [0, m.navIndex]
            return true
        end if
    end if
    return false
end function

' ---------------------------------------------------------------- content

sub onState()
    state = m.global.bus.playlistState
    if state = "ready" then
        reload()
    else if state = "error" then
        showMessage("Couldn't load the playlist." + chr(10) + m.global.bus.status + chr(10) + "Open Settings to check the URL.")
    else if m.rows.content = invalid then
        text = m.global.bus.status
        if text = "" then text = "Loading channels..."
        showMessage(text)
    end if
end sub

sub showMessage(text as string)
    m.message.text = text
    m.message.visible = true
end sub

sub reload()
    if m.global.bus.playlistState <> "ready" then return
    if m.mode = "sports" then
        m.reply = svcCall({ type: "sports" }, "onData")
    else
        m.reply = svcCall({ type: "home" }, "onData")
    end if
end sub

sub onData(event as object)
    if m.reply = invalid or not event.getRoSGNode().isSameNode(m.reply) then return
    m.reply = invalid
    data = event.getData()
    rows = []
    if m.mode = "sports" then
        links = [
            { kind: "link", key: "__cfb__", title: "College Football guide" }
            { kind: "link", key: "#teams", title: "Favorite teams" }
            { kind: "link", key: "__sports__", title: "All sports on now" }
        ]
        rows.Push({ title: "Sports", kind: "link", cards: links })
        if type(data.rows) = "roArray" then
            for each r in data.rows
                rows.Push({ title: r.title, kind: "game", cards: r.cards })
            end for
        end if
        if type(data.teams) = "roArray" and data.teams.Count() > 0 then rows.Push({ title: "Your teams", kind: "team", cards: data.teams })
        if rows.Count() = 1 then
            m.hint.text = "No live games right now (or the TV guide hasn't loaded yet). Games show up here as they start."
        else
            m.hint.text = "Up/Down: rows    OK: watch    Back: top bar"
        end if
    else
        if type(data.games) = "roArray" and data.games.Count() > 0 then rows.Push({ title: "Live sports", kind: "game", cards: data.games })
        if type(data.upcoming) = "roArray" and data.upcoming.Count() > 0 then rows.Push({ title: "Coming up", kind: "upcoming", cards: data.upcoming })
        if type(data.favs) = "roArray" and data.favs.Count() > 0 then
            title = data.favTitle
            if rows.Count() = 0 or rows[0].kind <> "game" then title = title + "   " + chr(183) + "   No live games right now"
            rows.Push({ title: title, kind: "channel", cards: data.favs })
        end if
        if type(data.myNext) = "roArray" and data.myNext.Count() > 0 then rows.Push({ title: "Your teams " + chr(183) + " next up", kind: "upcoming", cards: data.myNext })
        if type(data.cats) = "roArray" and data.cats.Count() > 0 then rows.Push({ title: "Categories", kind: "category", cards: data.cats })
        m.hint.text = "OK: watch    Back: top bar (Guide, Sports, Channels, Search, Settings)"
    end if
    showRows(rows)
end sub

function cardSize(kind as string) as object
    if kind = "nav" then return [200, 64]
    if kind = "game" then return [520, 300]
    if kind = "upcoming" then return [520, 260]
    if kind = "channel" then return [340, 300]
    return [380, 120] ' category, link, team
end function

sub showRows(contentRows as object)
    keep = m.rows.rowItemFocused
    rows = [{ title: "", kind: "nav", cards: navCards() }]
    rows.Append(contentRows)
    root = CreateObject("roSGNode", "ContentNode")
    sizes = []
    heights = []
    m.rowKinds = []
    for each r in rows
        row = root.CreateChild("ContentNode")
        row.title = r.title
        size = cardSize(r.kind)
        sizes.Push(size)
        if r.kind = "nav" then heights.Push(size[1] + 36) else heights.Push(size[1] + 76)
        m.rowKinds.Push(r.kind)
        for each c in r.cards
            n = row.CreateChild("ContentNode")
            n.addFields({ kind: c.kind, status: "", score: "", mine: false, chLogo: "", chName: "", teams: [], start: 0, endt: 0, row: [], key: "" })
            n.title = c.title
            for each f in ["kind", "status", "score", "mine", "chLogo", "chName", "teams", "start", "endt", "row", "key"]
                v = c[f]
                if v <> invalid then n.setField(f, v)
            end for
        end for
    end for
    m.message.visible = contentRows.Count() = 0
    if contentRows.Count() = 0 then showMessage("Nothing to show yet.")
    m.hint.visible = true
    m.rows.rowItemSize = sizes
    m.rows.rowHeights = heights
    m.rows.content = root
    if m.firstShow then
        ' Open on the first row of cards (the top bar is one Up away).
        m.firstShow = false
        if rows.Count() > 1 then m.rows.jumpToRowItem = [1, 0] else m.rows.jumpToRowItem = [0, m.navIndex]
    else if type(keep) = "roArray" and keep.Count() = 2 and keep[0] < rows.Count() then
        ' Keep your place when the rows refresh.
        r = keep[0]
        c = keep[1]
        n = root.getChild(r).getChildCount()
        if c >= n then c = n - 1
        if c >= 0 then m.rows.jumpToRowItem = [r, c]
    end if
    if m.top.active then m.rows.setFocus(true)
end sub

sub onCardSelected()
    sel = m.rows.rowItemSelected
    if type(sel) <> "roArray" or sel.Count() < 2 then return
    row = m.rows.content.getChild(sel[0])
    if row = invalid then return
    card = row.getChild(sel[1])
    if card = invalid then return
    kind = card.kind
    if kind = "nav" then
        openNav(card.key)
    else if kind = "category" then
        m.top.navigate = { action: "push", screen: "ChannelsScreen", params: { category: card.key } }
    else if kind = "link" then
        if card.key = "#teams" then
            m.top.navigate = { action: "push", screen: "OrganizeScreen", params: { mode: "teams" } }
        else
            m.top.navigate = { action: "push", screen: "ChannelsScreen", params: { category: card.key } }
        end if
    else if kind = "team" then
        m.top.navigate = { action: "push", screen: "OrganizeScreen", params: { mode: "teams" } }
    else
        playFromRow(row, card)
    end if
end sub

' Plays a card's channel, with that row's other channels as the up/down list.
sub playFromRow(row as object, card as object)
    if type(card.row) <> "roArray" or card.row.Count() = 0 then return
    items = []
    for i = 0 to row.getChildCount() - 1
        r = row.getChild(i).row
        if type(r) = "roArray" and r.Count() > 0 then items.Push(r)
    end for
    content = listToContent(items)
    category = "__sports__"
    if card.kind = "channel" then
        if favKeys().Count() > 0 then category = "__fav__" else category = "__recent__"
    end if
    m.top.navigate = { action: "push", screen: "PlayerScreen", params: { category: category, key: card.row[0], content: content } }
end sub
