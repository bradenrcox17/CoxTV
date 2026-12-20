sub init()
    for each id in ["ring", "bg", "badge", "badgeText", "status", "plate", "chLogo", "chName", "discA", "ringA", "logoA", "abbrA", "discB", "ringB", "logoB", "abbrB", "score", "title", "line2", "barBg", "bar"]
        m[id] = m.top.findNode(id)
    end for
    m.logoA.observeField("loadStatus", "onLogoA")
    m.logoB.observeField("loadStatus", "onLogoB")
    m.chLogo.observeField("loadStatus", "onChLogo")
    m.w = 520
    m.h = 300
    m.isNav = false
end sub

sub layout()
    if m.top.width > 0 then m.w = m.top.width
    if m.top.height > 0 then m.h = m.top.height
    m.bg.width = m.w
    m.bg.height = m.h
    m.ring.translation = [-7, -7]
    m.ring.width = m.w + 14
    m.ring.height = m.h + 14
    render()
end sub

sub onFocus()
    ' A row you've moved away from still has a "focused" card: it only gets the ring while its row has focus.
    m.ring.visible = m.isNav <> true and m.top.rowListHasFocus and m.top.rowHasFocus and m.top.focusPercent > 0.5
end sub

sub onContent()
    render()
end sub

sub hideAll()
    for each id in ["badge", "badgeText", "status", "plate", "chLogo", "chName", "discA", "ringA", "logoA", "abbrA", "discB", "ringB", "logoB", "abbrB", "score", "title", "line2", "barBg", "bar"]
        m[id].visible = false
    end for
end sub

sub render()
    c = m.top.itemContent
    if c = invalid then return
    hideAll()
    m.bg.visible = true
    m.isNav = false
    m.bg.blendColor = "0x141416FF"
    m.title.color = "0xEDEDEDFF"
    m.title.horizAlign = "left"
    kind = c.kind
    w = m.w
    h = m.h
    if kind = "game" or kind = "upcoming" then
        if kind = "game" then
            setBadge(c.status, 20, 20)
            setPlate(c, w - 150, 16, 130, 60)
        else
            m.status.text = c.status
            m.status.translation = [24, 24]
            m.status.width = w - 48
            m.status.visible = true
        end if
        teams = c.teams
        slot = 112
        cy = 78
        if type(teams) = "roArray" and teams.Count() = 2 then
            setSlot("A", teams[0], w / 2 - 70 - slot, cy, slot)
            setSlot("B", teams[1], w / 2 + 70, cy, slot)
            text = c.score
            if text = invalid or text = "" then text = "vs"
            m.score.text = text
            if text = "vs" then m.score.color = "0x6E6E75FF" else m.score.color = "0xEDEDEDFF"
            m.score.translation = [w / 2 - 70, cy]
            m.score.width = 140
            m.score.height = slot
            m.score.visible = true
        else
            setPlate(c, w / 2 - 120, cy, 240, slot)
        end if
        setText(m.title, c.title, 24, h - 86, w - 48)
        tag = ""
        if c.mine = true then tag = "Your team"
        if c.post <> invalid and c.post <> "" then
            if tag <> "" then tag = tag + " " + chr(183) + " "
            tag = tag + c.post
        end if
        if tag <> "" then
            setText(m.line2, tag, 24, h - 46, w - 48)
            m.line2.color = "0xFF8200FF"
        end if
    else if kind = "channel" then
        setPlate(c, 20, 20, w - 40, h - 130)
        setText(m.title, c.title, 20, h - 98, w - 40)
        if c.endt > c.start and c.start > 0 then
            frac = (nowSecs() - c.start) / (c.endt - c.start)
            if frac < 0 then frac = 0
            if frac > 1 then frac = 1
            m.barBg.translation = [20, h - 52]
            m.barBg.width = w - 40
            m.bar.translation = [20, h - 52]
            m.bar.width = (w - 40) * frac
            m.barBg.visible = true
            m.bar.visible = true
            setText(m.line2, minsLeftText(c.endt), 20, h - 40, w - 40)
        else
            setText(m.line2, c.chName, 20, h - 46, w - 40)
        end if
        m.line2.color = "0xA3A3A8FF"
    else if kind = "nav" then
        ' Stand-in for a top-bar item: the bar draws it.
        m.bg.visible = false
        m.isNav = true
    else if kind = "team" then
        teams = c.teams
        if type(teams) = "roArray" and teams.Count() > 0 then setSlot("A", teams[0], 20, (h - 84) / 2, 84)
        setText(m.title, c.title, 120, (h - 36) / 2, w - 140)
    else
        ' category / link: just the name
        setText(m.title, c.title, 24, (h - 36) / 2, w - 48)
    end if
end sub

sub setText(label as object, text as dynamic, x as float, y as float, width as float)
    if text = invalid then text = ""
    label.text = text
    label.translation = [x, y]
    label.width = width
    label.visible = true
end sub

sub setBadge(text as dynamic, x as float, y as float)
    label = "LIVE"
    if text <> invalid and text <> "" then label = "LIVE  " + UCase(text)
    m.badgeText.text = label
    m.badgeText.translation = [x + 16, y]
    m.badgeText.height = 40
    m.badgeText.width = 0
    tw = m.badgeText.boundingRect().width
    if tw < 40 then tw = 60
    if tw > m.w - 220 then
        tw = m.w - 220
        m.badgeText.width = tw
    end if
    m.badge.translation = [x, y]
    m.badge.width = tw + 32
    m.badge.height = 40
    m.badge.visible = true
    m.badgeText.visible = true
end sub

' The channel's playlist logo on a dark plate, or its name when it has none.
sub setPlate(c as object, x as float, y as float, w as float, h as float)
    m.plate.translation = [x, y]
    m.plate.width = w
    m.plate.height = h
    m.plate.visible = true
    m.chLogo.translation = [x + 8, y + 6]
    m.chLogo.width = w - 16
    m.chLogo.height = h - 12
    m.chName.translation = [x + 8, y]
    m.chName.width = w - 16
    m.chName.height = h
    m.chName.text = c.chName
    logo = c.chLogo
    if logo = invalid then logo = ""
    m.chLogo.uri = logo
    m.chLogo.visible = logo <> ""
    onChLogo()
end sub

sub onChLogo()
    if not m.plate.visible then return
    m.chName.visible = (m.chLogo.uri = "" or m.chLogo.loadStatus = "failed")
end sub

sub setSlot(which as string, t as object, x as float, y as float, size as float)
    disc = m["disc" + which]
    ring = m["ring" + which]
    logo = m["logo" + which]
    abbr = m["abbr" + which]
    for each n in [disc, ring]
        n.translation = [x, y]
        n.width = size
        n.height = size
        n.visible = true
    end for
    ring.blendColor = t.c
    inner = Int(size * 0.66)
    logo.translation = [x + (size - inner) / 2, y + (size - inner) / 2]
    logo.width = inner
    logo.height = inner
    logo.uri = t.l
    logo.visible = t.l <> ""
    abbr.text = t.a
    abbr.translation = [x, y]
    abbr.width = size
    abbr.height = size
    abbr.visible = t.l = ""
end sub

sub onLogoA()
    if m.logoA.loadStatus = "failed" and m.discA.visible then m.abbrA.visible = true
end sub

sub onLogoB()
    if m.logoB.loadStatus = "failed" and m.discB.visible then m.abbrB.visible = true
end sub
