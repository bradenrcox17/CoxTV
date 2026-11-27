sub init()
    m.video = m.top.findNode("video")
    m.loading = m.top.findNode("loading")
    m.errorBox = m.top.findNode("errorBox")
    m.errorTitle = m.top.findNode("errorTitle")
    m.errorMsg = m.top.findNode("errorMsg")
    m.info = m.top.findNode("info")
    m.infoInitials = m.top.findNode("infoInitials")
    m.infoLogo = m.top.findNode("infoLogo")
    m.infoNum = m.top.findNode("infoNum")
    m.infoFav = m.top.findNode("infoFav")
    m.infoName = m.top.findNode("infoName")
    m.infoClock = m.top.findNode("infoClock")
    m.infoTitle = m.top.findNode("infoTitle")
    m.infoTime = m.top.findNode("infoTime")
    m.infoBarBg = m.top.findNode("infoBarBg")
    m.infoBar = m.top.findNode("infoBar")
    m.infoLeft = m.top.findNode("infoLeft")
    m.infoDesc = m.top.findNode("infoDesc")
    m.infoNext = m.top.findNode("infoNext")
    m.mini = m.top.findNode("mini")
    m.miniTitle = m.top.findNode("miniTitle")
    m.miniList = m.top.findNode("miniList")
    m.infoTimer = m.top.findNode("infoTimer")
    m.zapTimer = m.top.findNode("zapTimer")
    m.retryTimer = m.top.findNode("retryTimer")
    m.clockTimer = m.top.findNode("clockTimer")
    m.stallTimer = m.top.findNode("stallTimer")
    m.badge = m.top.findNode("badge")
    m.badgeText = m.top.findNode("badgeText")
    m.badgeTimer = m.top.findNode("badgeTimer")
    m.recentTimer = m.top.findNode("recentTimer")
    m.samePrompt = m.top.findNode("samePrompt")
    m.sameTitle = m.top.findNode("sameTitle")
    m.sameBody = m.top.findNode("sameBody")
    m.sameList = m.top.findNode("sameList")
    m.sameNotice = m.top.findNode("sameNotice")
    m.sameNoticeText = m.top.findNode("sameNoticeText")
    m.sameTimer = m.top.findNode("sameTimer")
    m.sameNoticeTimer = m.top.findNode("sameNoticeTimer")
    m.bug = m.top.findNode("bug")
    m.bugBg = m.top.findNode("bugBg")
    m.bugScore = m.top.findNode("bugScore")
    m.bugStatus = m.top.findNode("bugStatus")
    m.bugChannel = m.top.findNode("bugChannel")
    m.controls = m.top.findNode("controls")
    m.gamesTimer = m.top.findNode("gamesTimer")
    m.controls.observeField("rowItemSelected", "onControlSelected")
    m.controls.observeField("rowItemFocused", "onControlMoved")
    m.otherCards = []
    m.gamesTimer.observeField("fire", "requestGames")
    m.games = []
    m.gamesReply = invalid

    m.video.observeField("state", "onVideoState")
    m.miniList.observeField("itemSelected", "onMiniSelected")
    m.infoLogo.observeField("loadStatus", "onLogoStatus")
    m.infoTimer.observeField("fire", "hideInfo")
    m.zapTimer.observeField("fire", "startPlayback")
    m.retryTimer.observeField("fire", "playCandidate")
    m.clockTimer.observeField("fire", "onClockTick")
    m.stallTimer.observeField("fire", "onStall")
    m.badgeTimer.observeField("fire", "showBadgeNow")
    m.recentTimer.observeField("fire", "onRecentTimer")
    m.sameTimer.observeField("fire", "onSameTimeout")
    m.sameNoticeTimer.observeField("fire", "hideSameNotice")
    m.sameList.observeField("itemSelected", "onSameChoice")
    m.top.observeField("params", "onParams")
    m.top.observeField("active", "onActive")
    m.top.observeField("closed", "onClosed")
    m.top.observeField("remote", "onRemote")
    ' When the guide finishes loading (or refreshes), re-fetch now/next for the overlay.
    m.global.bus.observeFieldScoped("epgVersion", "onEpgChanged")

    m.content = invalid
    m.channel = invalid
    m.index = -1
    m.prevIndex = -1
    m.playingKey = ""
    m.candidates = []
    m.cand = 0
    m.hasPlayed = false   ' the current candidate has played at least once
    m.reconnects = 0      ' reconnects since it last played
    m.nowNow = invalid
    m.nowNext = invalid
    m.listReply = invalid
    m.nowNextReply = invalid
    m.category = "__all__"
    m.wantKey = ""
    m.sameReply = invalid
    m.rowReply = invalid
    m.sameOk = ""         ' channel key that plays without asking (chosen on the prompt)
    m.sameOther = invalid ' the other channel's list row while the prompt is up
    m.clockTimer.control = "start"
    ' Lets the data service hold heavy guide work until this stream has settled.
    m.global.bus.playerOpen = true
    m.global.bus.playingSince = 0
end sub

sub onParams()
    requestGames()
    m.gamesTimer.control = "start"
    p = m.top.params
    if p.category <> invalid then m.category = p.category
    if p.key <> invalid then m.wantKey = p.key
    if p.content <> invalid then
        setList(p.content)
    else
        m.loading.visible = true
        m.listReply = svcCall({ type: "list", category: m.category }, "onList")
    end if
end sub

sub onActive()
    if not m.top.active then return
    if m.mini.visible then
        m.miniList.setFocus(true)
    else
        m.top.setFocus(true)
    end if
end sub

sub onEpgChanged()
    if m.channel <> invalid then m.nowNextReply = svcCall({ type: "nowNext", key: m.channel.id }, "onNowNext")
end sub

sub onClosed()
    if m.global.hasField("remote") and m.global.remote <> invalid then
        m.global.remote.playing = {}
        m.global.remote.leave = true ' frees the channel on the stream server sooner
    end if
    m.global.bus.unobserveFieldScoped("epgVersion")
    m.global.bus.playerOpen = false
    m.global.bus.playingSince = 0
    m.video.control = "stop"
    m.infoTimer.control = "stop"
    m.zapTimer.control = "stop"
    m.retryTimer.control = "stop"
    m.clockTimer.control = "stop"
    m.stallTimer.control = "stop"
    m.badgeTimer.control = "stop"
    m.gamesTimer.control = "stop"
end sub

sub onList(event as object)
    if m.listReply = invalid or not event.getRoSGNode().isSameNode(m.listReply) then return
    m.listReply = invalid
    content = listToContent(event.getData().items)
    if (content = invalid or content.getChildCount() = 0) and m.category <> "__all__" then
        m.category = "__all__"
        m.listReply = svcCall({ type: "list", category: m.category }, "onList")
        return
    end if
    setList(content)
end sub

sub setList(content as dynamic)
    m.content = content
    if content = invalid or content.getChildCount() = 0 then
        m.loading.visible = false
        showError("No channels", "This category is empty.")
        return
    end if
    idx = -1
    for i = 0 to content.getChildCount() - 1
        if content.getChild(i).id = m.wantKey then
            idx = i
            exit for
        end if
    end for
    m.miniList.content = content
    m.miniTitle.text = categoryLabel(m.category)
    if idx < 0 and m.wantKey <> "" then
        ' The channel isn't in this list ("All" stops at 5,000 channels, and ESPN+ and Flo
        ' channels come later in the playlist): fetch it and add it, rather than play the first.
        m.loading.visible = true
        m.rowReply = svcCall({ type: "row", key: m.wantKey }, "onWantedRow")
        return
    end if
    if idx < 0 then idx = 0
    tune(idx, true)
end sub

sub onWantedRow(event as object)
    if m.rowReply = invalid or not event.getRoSGNode().isSameNode(m.rowReply) then return
    m.rowReply = invalid
    data = event.getData()
    if m.content = invalid then return
    if type(data.row) = "roArray" then
        appendContentRows(m.content, [data.row], 0, 1)
        tune(m.content.getChildCount() - 1, true)
    else
        tune(0, true)
    end if
end sub

' ---------------------------------------------------------------- tuning

sub tune(index as integer, immediate as boolean)
    if m.content = invalid then return
    n = m.content.getChildCount()
    if n = 0 then return
    index = ((index mod n) + n) mod n
    if index <> m.index and m.index >= 0 then m.prevIndex = m.index
    m.index = index
    m.channel = m.content.getChild(index)
    m.nowNow = invalid
    ' Drop any reconnect or watchdog still pending for the previous channel.
    m.retryTimer.control = "stop"
    m.stallTimer.control = "stop"
    hideBadge()
    m.recentTimer.control = "stop"
    updateInfo()
    updateGameUi()
    showInfo()
    m.nowNextReply = svcCall({ type: "nowNext", key: m.channel.id }, "onNowNext")
    m.zapTimer.control = "stop"
    if immediate then
        startPlayback()
    else
        ' Debounced so holding Up/Down skims channels without starting every stream.
        m.zapTimer.control = "start"
    end if
end sub

sub startPlayback()
    ch = m.channel
    if ch = invalid then return
    if ch.id = m.playingKey and m.video.state = "playing" then return
    hideSamePrompt()
    ' Through the stream server: is this game already streaming on another channel?
    if ch.id <> m.sameOk and useStreamServer() and serverIdOf(ch.url) <> "" then
        m.sameReply = svcCall({ type: "sameGame", key: ch.id, url: ch.url }, "onSameGame")
        m.sameTimer.control = "stop"
        m.sameTimer.control = "start"
        return ' continues in onSameGame (or onSameTimeout)
    end if
    beginPlayback()
end sub

sub beginPlayback()
    ch = m.channel
    if ch = invalid then return
    m.sameReply = invalid
    m.sameTimer.control = "stop"
    m.playingKey = ch.id
    ' Through the stream server first when linked (TVs on the same channel share one provider
    ' connection), then the provider link directly if the server can't play it.
    m.candidates = []
    viaServer = serverStreamUrl(ch.url)
    if viaServer <> "" then m.candidates.Push({ url: viaServer, format: "hls" })
    m.candidates.Append(streamCandidates(ch.url))
    m.cand = 0
    m.hasPlayed = false
    if m.global.hasField("remote") and m.global.remote <> invalid then m.global.remote.playing = { name: ch.title, id: serverIdOf(ch.url) }
    m.reconnects = 0
    m.altUrls = invalid  ' other copies of this channel, fetched only if it won't start
    m.altIndex = 0
    m.altReply = invalid
    m.errorBox.visible = false
    playCandidate()
    regWrite("lastKey", ch.id)
    regWrite("lastCategory", m.category)
end sub

sub playCandidate()
    m.retryTimer.control = "stop"
    if m.channel = invalid or m.cand >= m.candidates.Count() then return
    c = m.candidates[m.cand]
    print "CoxTV: play "; m.channel.title; " ["; c.format; "] "; c.url
    vc = CreateObject("roSGNode", "ContentNode")
    vc.setFields({ url: c.url, streamFormat: c.format, title: m.channel.title, live: true })
    ' Once this stream has proven it works, don't let one bad segment or playlist reload
    ' end playback. (Not on the first try, so a URL that doesn't work at all still fails
    ' quickly and falls back to the next candidate.)
    if m.hasPlayed and vc.hasField("ignoreStreamErrors") then vc.ignoreStreamErrors = true
    if not m.hasPlayed then m.loading.visible = true
    m.video.control = "stop"
    m.video.content = vc
    m.video.control = "play"
    ' Watchdog: a first start gets longer (provider channels can take a while to spin up).
    m.stallTimer.control = "stop"
    if m.hasPlayed then
        m.stallTimer.duration = 15
    else
        m.stallTimer.duration = 25
    end if
    m.stallTimer.control = "start"
end sub

sub onVideoState()
    state = m.video.state
    ' playingSince restarts whenever the stream isn't playing (starting, zapping, stalling),
    ' so the data service only does heavy guide work while playback is steady.
    if state = "playing" then
        if m.global.bus.playingSince = 0 then m.global.bus.playingSince = nowSecs()
    else if state <> "paused" then
        m.global.bus.playingSince = 0
    end if
    if state = "playing" then
        m.stallTimer.control = "stop"
        m.loading.visible = false
        m.errorBox.visible = false
        hideBadge()
        if not m.hasPlayed then
            m.recentTimer.control = "stop"
            m.recentTimer.control = "start"
        end if
        m.hasPlayed = true
        m.reconnects = 0
    else if state = "buffering" then
        if m.hasPlayed then
            ' A stall mid-stream: keep the picture, show a small note only if it lasts,
            ' and reconnect if it doesn't recover on its own.
            showBadge("Buffering...")
            m.stallTimer.control = "stop"
            m.stallTimer.duration = 12
            m.stallTimer.control = "start"
        else
            m.loading.visible = true
        end if
    else if state = "error" then
        print "CoxTV: playback error "; m.video.errorCode; " "; m.video.errorMsg
        m.stallTimer.control = "stop"
        if m.hasPlayed then
            reconnect() ' the stream worked a moment ago: a hiccup, so try the same URL again
        else if m.cand + 1 < m.candidates.Count() then
            m.cand = m.cand + 1 ' fall back, e.g. from the .m3u8 guess to the original .ts URL
            playCandidate()
        else
            failOrTryNextCopy("Can't play " + m.channel.title, m.video.errorMsg + " (error " + m.video.errorCode.ToStr() + ")")
        end if
    else if state = "finished" then
        ' Live streams should never finish; the provider dropped us. Reconnect.
        m.stallTimer.control = "stop"
        reconnect()
    end if
end sub

' Stuck loading or buffering for too long.
sub onStall()
    if m.channel = invalid or m.errorBox.visible then return
    state = m.video.state
    if state = "playing" or state = "paused" then return
    print "CoxTV: stalled ("; state; ")"
    if m.hasPlayed then
        reconnect()
    else if m.cand + 1 < m.candidates.Count() then
        m.cand = m.cand + 1
        playCandidate()
    else
        m.video.control = "stop"
        failOrTryNextCopy("Can't play " + m.channel.title, "The channel didn't start. It may be offline right now.")
    end if
end sub

' Quietly re-opens the current stream with a growing delay; gives up after a few tries in a row.
sub reconnect()
    delays = [1, 2, 3, 5, 8, 10]
    if m.reconnects >= delays.Count() then
        m.video.control = "stop"
        m.loading.visible = false
        hideBadge()
        showError("Lost the signal for " + m.channel.title, "The channel stopped sending video.")
        return
    end if
    m.retryTimer.duration = delays[m.reconnects]
    m.reconnects = m.reconnects + 1
    print "CoxTV: reconnect #"; m.reconnects; " in "; m.retryTimer.duration; "s"
    showBadge("Reconnecting...")
    m.retryTimer.control = "stop"
    m.retryTimer.control = "start"
end sub

sub retryNow()
    m.errorBox.visible = false
    m.playingKey = ""
    startPlayback()
end sub

' The badge appears only if the stall outlasts badgeTimer, so brief hiccups stay invisible.
sub showBadge(text as string)
    m.badgeText.text = text
    if not m.badge.visible then
        m.badgeTimer.control = "stop"
        m.badgeTimer.control = "start"
    end if
end sub

sub showBadgeNow()
    if m.video.state <> "playing" then m.badge.visible = true
end sub

sub hideBadge()
    m.badgeTimer.control = "stop"
    m.badge.visible = false
end sub

sub showError(title as string, msg as string)
    m.errorTitle.text = title
    m.errorMsg.text = msg
    m.errorBox.visible = true
end sub

' ---------------------------------------------------------------- overlay

' The overlay, with focus on its buttons (or where you were). Hides after 8 seconds without a key.
sub showInfo()
    wasVisible = m.info.visible
    m.info.visible = true
    buildControls(not wasVisible)
    if not m.mini.visible and not m.samePrompt.visible then m.controls.setFocus(true)
    m.infoTimer.control = "stop"
    m.infoTimer.control = "start"
end sub

sub hideInfo()
    m.info.visible = false
    m.infoTimer.control = "stop"
    if m.controls.isInFocusChain() then m.top.setFocus(true)
end sub

' Moving around the controls keeps the overlay up.
sub onControlMoved()
    if not m.info.visible then return
    m.infoTimer.control = "stop"
    m.infoTimer.control = "start"
end sub

' "Other live games" (when any are on) and the buttons. [fresh]: focus the first button;
' otherwise keep your place.
sub buildControls(fresh as boolean)
    keep = m.controls.rowItemFocused
    root = CreateObject("roSGNode", "ContentNode")
    sizes = []
    heights = []
    labels = []
    if m.otherCards.Count() > 0 then
        row = root.CreateChild("ContentNode")
        row.title = "Other live games"
        for each g in m.otherCards
            n = row.CreateChild("ContentNode")
            n.addFields({ kind: "game", teams: [], score: "", status: "", chName: "", row: [] })
            n.title = g.title
            for each f in ["teams", "score", "status", "chName", "row"]
                if g[f] <> invalid then n.setField(f, g[f])
            end for
        end for
        sizes.Push([330, 80])
        heights.Push(140)
        labels.Push(true)
    end if
    buttons = root.CreateChild("ContentNode")
    btns = []
    if m.errorBox.visible then btns.Push(["retry", "Try again"])
    btns.Push(["channels", "Channels"])
    btns.Push(["guide", "TV Guide"])
    isFav = m.channel <> invalid and m.channel.starRating >= 100
    if isFav then btns.Push(["fav", "Favorited"]) else btns.Push(["fav", "Favorite"])
    if m.prevIndex >= 0 then btns.Push(["prev", "Previous channel"])
    for each b in btns
        n = buttons.CreateChild("ContentNode")
        n.addFields({ kind: "button", key: b[0] })
        n.title = b[1]
    end for
    sizes.Push([240, 64])
    heights.Push(84)
    labels.Push(false)
    m.controls.showRowLabel = labels
    m.controls.rowItemSize = sizes
    m.controls.rowHeights = heights
    ' Bottom row sits just above the info card.
    total = 0
    for each h in heights
        total = total + h
    end for
    m.controls.translation = [64, 748 - total]
    m.controls.content = root
    last = root.getChildCount() - 1
    if fresh or type(keep) <> "roArray" or keep.Count() < 2 or keep[0] > last then
        m.controls.jumpToRowItem = [last, 0]
    else
        c = keep[1]
        n = root.getChild(keep[0]).getChildCount()
        if c >= n then c = n - 1
        m.controls.jumpToRowItem = [keep[0], c]
    end if
end sub

sub onControlSelected()
    sel = m.controls.rowItemSelected
    if type(sel) <> "roArray" or sel.Count() < 2 or m.controls.content = invalid then return
    item = m.controls.content.getChild(sel[0]).getChild(sel[1])
    if item = invalid then return
    if item.kind = "game" then
        switchToGame(item)
        return
    end if
    key = item.key
    if key = "retry" then
        retryNow()
        showInfo()
    else if key = "channels" then
        openMini()
    else if key = "guide" then
        hideInfo()
        m.top.navigate = { action: "push", screen: "GuideScreen", params: { category: m.category } }
    else if key = "fav" then
        toggleFav(m.channel)
        buildControls(false)
    else if key = "prev" then
        if m.prevIndex >= 0 then tune(m.prevIndex, true)
    end if
end sub

sub onClockTick()
    m.infoClock.text = fmtClock(nowSecs())
    if m.info.visible then renderProgram()
end sub

sub updateInfo()
    ch = m.channel
    m.infoNum.text = ch.shortDescriptionLine2
    m.infoName.text = ch.title
    m.infoInitials.text = initials(ch.title)
    m.infoLogo.uri = ch.hdPosterUrl
    onLogoStatus()
    m.infoClock.text = fmtClock(nowSecs())
    setFavVisual(ch.starRating >= 100)
    ' Provisional now-playing from the list until the nowNext reply arrives.
    if ch.description <> "" then
        m.nowNow = [ch.playStart, ch.length, ch.description, ""]
    end if
    m.nowNext = invalid
    renderProgram()
end sub

sub setFavVisual(isFav as boolean)
    m.infoFav.visible = isFav
    if isFav then
        m.infoName.translation = [526, 794]
    else
        m.infoName.translation = [480, 794]
    end if
end sub

sub onLogoStatus()
    m.infoInitials.visible = (m.infoLogo.uri = "" or m.infoLogo.loadStatus = "failed")
end sub

sub onNowNext(event as object)
    if m.nowNextReply = invalid or not event.getRoSGNode().isSameNode(m.nowNextReply) then return
    res = event.getData()
    m.nowNow = res.now
    m.nowNext = res.next
    renderProgram()
end sub

sub renderProgram()
    p = m.nowNow
    if p = invalid then
        m.infoTitle.text = "No program information"
        m.infoTime.text = ""
        m.infoLeft.text = ""
        m.infoDesc.text = ""
        m.infoBar.visible = false
        m.infoBarBg.visible = false
    else
        m.infoTitle.text = p[2]
        m.infoTime.text = fmtRange(p[0], p[1])
        m.infoLeft.text = minsLeftText(p[1])
        m.infoDesc.text = p[3]
        frac = 0
        if p[1] > p[0] then frac = (nowSecs() - p[0]) / (p[1] - p[0])
        if frac < 0 then frac = 0
        if frac > 1 then frac = 1
        m.infoBar.width = 800 * frac
        m.infoBar.visible = true
        m.infoBarBg.visible = true
    end if
    if m.nowNext <> invalid then
        m.infoNext.text = "Next   " + fmtClock(m.nowNext[0]) + "   " + m.nowNext[2]
        m.infoDesc.text = m.infoNext.text ' one line under the title: what's next, else the description
    else
        m.infoNext.text = ""
    end if
end sub

' ---------------------------------------------------------------- mini guide

sub openMini()
    if m.content = invalid then return
    hideInfo()
    m.mini.visible = true
    if m.index >= 0 then m.miniList.jumpToItem = m.index
    m.miniList.setFocus(true)
end sub

sub closeMini()
    m.mini.visible = false
    m.top.setFocus(true)
end sub

sub onMiniSelected()
    idx = m.miniList.itemSelected
    closeMini()
    tune(idx, true)
end sub

sub toggleFav(ch as dynamic)
    if ch = invalid then return
    isFav = toggleFavorite(ch.id)
    if isFav then
        ch.starRating = 100
    else
        ch.starRating = 0
    end if
    if m.channel <> invalid and ch.isSameNode(m.channel) then
        setFavVisual(isFav)
    end if
end sub

' While watching, nothing but OK (or any arrow) opens the overlay; everything else is a button
' on it. Up/Down no longer change channel.
function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false

    if m.samePrompt.visible then
        if key = "back" then watchPickedAnyway() ' Back watches the channel that was picked
        return true
    end if

    if m.mini.visible then
        if key = "back" or key = "right" or key = "left" then closeMini()
        return true
    end if

    if key = "play" then
        if m.video.state = "paused" then
            m.video.control = "resume"
        else if m.video.state = "playing" then
            m.video.control = "pause"
        end if
        return true
    end if

    if m.info.visible then
        if key = "back" then
            hideInfo()
        else
            ' A key the controls didn't use (Up on the top row, Left on the first item...).
            if not m.controls.isInFocusChain() then m.controls.setFocus(true)
            onControlMoved()
        end if
        return true
    end if

    if key = "back" then return false ' leaves the player
    if key = "OK" or key = "up" or key = "down" or key = "left" or key = "right" or key = "info" or key = "options" then
        showInfo()
        return true
    end if
    return false
end function

' ---------------------------------------------------------------- same game elsewhere

sub onSameGame(event as object)
    if m.sameReply = invalid or not event.getRoSGNode().isSameNode(m.sameReply) then return
    m.sameReply = invalid
    m.sameTimer.control = "stop"
    data = event.getData()
    if m.channel = invalid or data.key <> m.channel.id then return
    if type(data.row) <> "roArray" then
        beginPlayback()
        return
    end if
    if data.full = true then
        showSameNotice("Every stream is in use, so you're watching this game on " + data.row[1] + ".")
        joinSameGame(data.row)
    else
        showSamePrompt(data.row)
    end if
end sub

' The data service was busy or the server slow: never hold the channel up for it.
sub onSameTimeout()
    if m.sameReply = invalid then return
    m.sameReply = invalid
    beginPlayback()
end sub

sub showSamePrompt(row as object)
    m.sameOther = row
    m.loading.visible = false
    m.sameTitle.text = "This game is already on " + row[1]
    m.sameBody.text = "Someone is watching it there. Join them to save a stream, or watch this channel anyway."
    items = CreateObject("roSGNode", "ContentNode")
    items.CreateChild("ContentNode").title = "Join them"
    items.CreateChild("ContentNode").title = "Watch this channel"
    m.sameList.content = items
    m.sameList.jumpToItem = 0
    hideInfo()
    m.samePrompt.visible = true
    m.sameList.setFocus(true)
end sub

sub hideSamePrompt()
    if not m.samePrompt.visible then return
    m.samePrompt.visible = false
    m.sameOther = invalid
    m.top.setFocus(true)
end sub

sub onSameChoice()
    row = m.sameOther
    if row = invalid then return
    if m.sameList.itemSelected = 0 then
        joinSameGame(row)
    else
        watchPickedAnyway()
    end if
end sub

sub watchPickedAnyway()
    hideSamePrompt()
    if m.channel = invalid then return
    m.sameOk = m.channel.id
    startPlayback()
end sub

' Plays the other channel (adding it to this list if it isn't in it). "Previous channel"
' stays the one watched before the channel that was skipped.
sub joinSameGame(row as object)
    hideSamePrompt()
    idx = -1
    for i = 0 to m.content.getChildCount() - 1
        if m.content.getChild(i).id = row[0] then
            idx = i
            exit for
        end if
    end for
    if idx < 0 then
        appendContentRows(m.content, [row], 0, 1)
        idx = m.content.getChildCount() - 1
    end if
    cameFrom = m.prevIndex
    m.sameOk = row[0]
    tune(idx, true)
    m.prevIndex = cameFrom
end sub

sub showSameNotice(text as string)
    m.sameNoticeText.text = text
    m.sameNotice.visible = true
    m.sameNoticeTimer.control = "stop"
    m.sameNoticeTimer.control = "start"
end sub

sub hideSameNotice()
    m.sameNotice.visible = false
end sub

' ---------------------------------------------------------------- copies of a channel

' Every way to play this URL failed before it ever played: try the channel's next copy
' (HD / FHD / backup feeds folded into one entry), else show the error.
sub failOrTryNextCopy(title as string, msg as string)
    m.pendingError = { title: title, msg: msg }
    if m.altUrls = invalid then
        if m.altReply = invalid then m.altReply = svcCall({ type: "sources", key: m.channel.id }, "onSources")
        return ' continues in onSources
    end if
    if m.altIndex < m.altUrls.Count() then
        url = m.altUrls[m.altIndex]
        m.altIndex = m.altIndex + 1
        print "CoxTV: trying copy "; m.altIndex; " of "; m.altUrls.Count()
        m.candidates = streamCandidates(url)
        m.cand = 0
        playCandidate()
        return
    end if
    m.loading.visible = false
    hideBadge()
    showError(title, msg)
end sub

sub onSources(event as object)
    if m.altReply = invalid or not event.getRoSGNode().isSameNode(m.altReply) then return
    m.altReply = invalid
    data = event.getData()
    if m.channel = invalid or data.key <> m.channel.id then return
    m.altUrls = data.urls
    if m.altUrls = invalid then m.altUrls = []
    failOrTryNextCopy(m.pendingError.title, m.pendingError.msg)
end sub

' Counts as recently watched once it has played for a few seconds.
sub onRecentTimer()
    if m.channel <> invalid and m.video.state = "playing" then addRecent(m.channel.id)
end sub

' Channel up/down and previous from the phone app or tv.thecoxhome.com (Remote).
sub onRemote()
    cmd = m.top.remote
    if m.content = invalid then return
    if m.mini.visible then closeMini()
    if cmd = "up" then
        tune(m.index + 1, false)
    else if cmd = "down" then
        tune(m.index - 1, false)
    else if cmd = "prev" and m.prevIndex >= 0 then
        tune(m.prevIndex, true)
    end if
end sub

' ---------------------------------------------------------------- live games (scorebug, other games)

sub requestGames()
    m.gamesReply = svcCall({ type: "games" }, "onGames")
end sub

sub onGames(event as object)
    if m.gamesReply = invalid or not event.getRoSGNode().isSameNode(m.gamesReply) then return
    m.gamesReply = invalid
    data = event.getData()
    if type(data.games) = "roArray" then m.games = data.games else m.games = []
    updateGameUi()
end sub

' The scorebug for the game on this channel, and the other live games (each once, not this one).
sub updateGameUi()
    if m.channel = invalid then return
    current = invalid
    for each g in m.games
        if type(g.row) = "roArray" and g.row.Count() > 0 and g.row[0] = m.channel.id then current = g
    end for
    if current <> invalid and type(current.teams) = "roArray" and current.teams.Count() = 2 then
        setBugSlot("A", current.teams[0])
        setBugSlot("B", current.teams[1])
        score = current.score
        if score = invalid or score = "" then score = "vs"
        m.bugScore.text = score
        m.bugStatus.text = current.status
        m.bugChannel.text = current.chName
        m.bugBg.width = 720
        m.bug.visible = true
    else
        m.bug.visible = false
    end if
    others = []
    for each g in m.games
        isCurrent = current <> invalid and (g.title = current.title)
        if type(g.row) = "roArray" and g.row.Count() > 0 and g.row[0] <> m.channel.id and not isCurrent then others.Push(g)
    end for
    m.otherCards = others
    if m.info.visible then buildControls(false)
end sub

sub setBugSlot(w as string, t as object)
    m.top.findNode("bugRing" + w).blendColor = t.c
    logo = m.top.findNode("bugLogo" + w)
    abbr = m.top.findNode("bugAbbr" + w)
    logo.uri = t.l
    logo.visible = t.l <> ""
    abbr.text = t.a
    abbr.visible = t.l = ""
end sub

' Switch to the picked game (adding its channel to the channel list when it isn't in it).
sub switchToGame(card as object)
    if card = invalid or type(card.row) <> "roArray" or card.row.Count() = 0 or m.content = invalid then return
    key = card.row[0]
    for i = 0 to m.content.getChildCount() - 1
        if m.content.getChild(i).id = key then
            tune(i, true)
            return
        end if
    end for
    appendContentRows(m.content, [card.row], 0, 1)
    tune(m.content.getChildCount() - 1, true)
end sub
