sub init()
    for each id in ["bg", "discA", "ringA", "logoA", "abbrA", "discB", "ringB", "logoB", "abbrB", "line1", "line2"]
        m[id] = m.top.findNode(id)
    end for
end sub

sub render()
    c = m.top.itemContent
    if c = invalid then return
    teams = c.teams
    two = type(teams) = "roArray" and teams.Count() = 2
    for each w in ["A", "B"]
        t = invalid
        if two then
            if w = "A" then t = teams[0] else t = teams[1]
        end if
        m["disc" + w].visible = t <> invalid
        m["ring" + w].visible = t <> invalid
        m["logo" + w].visible = t <> invalid and t.l <> ""
        m["abbr" + w].visible = t <> invalid and t.l = ""
        if t <> invalid then
            m["ring" + w].blendColor = t.c
            m["logo" + w].uri = t.l
            m["abbr" + w].text = t.a
        end if
    end for
    text = c.score
    if text = invalid or text = "" then text = c.status
    m.line1.text = text
    m.line2.text = c.chName
    onFocus()
end sub

sub onFocus()
    focused = m.top.rowListHasFocus and m.top.rowHasFocus and m.top.focusPercent > 0.5
    if focused then
        m.bg.blendColor = "0xEDEDEDFF"
        m.line1.color = "0x0A0A0BFF"
        m.line2.color = "0x3A3A40FF"
    else
        m.bg.blendColor = "0x0C0C0EE6"
        m.line1.color = "0xFFFFFFFF"
        m.line2.color = "0xA3A3A8FF"
    end if
end sub
