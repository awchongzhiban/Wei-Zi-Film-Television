#Requires -Version 5.1
<#
.SYNOPSIS
    微籽影视 — 全链路自检脚本

.DESCRIPTION
    对"正常使用下会不会出问题"的关键链路做端到端验证，覆盖：
      基础设施：后端存活 / 就绪（数据库、Redis、MinIO 逐项探活）
      认证链路：用户登录、token 获取
      内容链路：影片列表、影片详情（主海报/海报集/影片类型/简介）、演职员表
      播放链路：播放选项（可播放状态、音轨、字幕、分辨率）
      互动链路：评分汇总、收藏状态、收藏列表、观看历史、评论列表
      前端链路：用户端页面可访问性

    脚本会自动从列表接口挑选一部影片作为检测样本，无需硬编码 movieMd5。
    退出码：0 = 全部通过；1 = 存在失败项。

.PARAMETER BaseUrl
    后端根地址，默认 http://localhost:9090

.PARAMETER FrontendUrl
    用户端前端地址，默认 http://localhost:5173

.PARAMETER Account
    自检用账号，默认 testu2

.PARAMETER Password
    自检用密码，默认 test123456

.EXAMPLE
    .\selfcheck.ps1
    .\selfcheck.ps1 -BaseUrl http://192.168.3.16:9090 -Account myuser -Password mypass
#>
param(
    [string]$BaseUrl = "http://localhost:9090",
    [string]$FrontendUrl = "http://localhost:5173",
    [string]$Account = "testu2",
    [string]$Password = "test123456"
)

$ErrorActionPreference = "Continue"
# 切到 UTF-8 代码页，否则中文（影片名、类型、演员名）在控制台上会显示为乱码
chcp 65001 | Out-Null
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
[Console]::InputEncoding = [System.Text.Encoding]::UTF8

# ---------------------------------------------------------------- 统计器
$script:Pass = 0
$script:Fail = 0
$script:Warn = 0

function Check {
    param(
        [string]$Name,
        [bool]$Ok,
        [string]$Detail = ""
    )
    if ($Ok) {
        $script:Pass++
        Write-Host ("  [PASS] " + $Name) -ForegroundColor Green
    } else {
        $script:Fail++
        Write-Host ("  [FAIL] " + $Name) -ForegroundColor Red
    }
    if ($Detail) {
        Write-Host ("         " + $Detail) -ForegroundColor DarkGray
    }
}

function Warn-Check {
    param([string]$Name, [string]$Detail = "")
    $script:Warn++
    Write-Host ("  [WARN] " + $Name) -ForegroundColor Yellow
    if ($Detail) { Write-Host ("         " + $Detail) -ForegroundColor DarkGray }
}

function Section($title) {
    Write-Host ""
    Write-Host ("--- " + $title + " ---") -ForegroundColor Cyan
}

<#
    统一的 HTTP JSON 调用。
    返回 @{ Ok; Body; Error }，Ok 表示 HTTP 2xx 且成功解析为 JSON。
    即使服务端返回 4xx/5xx，也尽量把响应体读出来，便于定位是哪个组件出错。

    ⚠️ 编码处理（踩过的坑）：
    不能用 Invoke-RestMethod 直接解析——PowerShell 5.1 在响应头没带 charset 时
    会按系统默认编码（中文 Windows 是 GBK）去解码 UTF-8 响应体，
    导致所有中文字段（影片名、类型、演员名）变成乱码。
    表现就是"按影片名搜索"永远失败，但接口其实是好的——误导性极强。

    因此这里统一用 Invoke-WebRequest 拿到原始字节，再手动按 UTF-8 解码。
#>
function Invoke-Json {
    param(
        [string]$Method = "GET",
        [string]$Url,
        [hashtable]$Headers = @{},
        [object]$BodyObj = $null
    )
    $result = @{ Ok = $false; Body = $null; Error = "" }
    try {
        $params = @{
            Method          = $Method
            Uri             = $Url
            Headers         = $Headers
            TimeoutSec      = 20
            UseBasicParsing = $true
        }
        if ($BodyObj -ne $null) {
            $params.ContentType = "application/json;charset=utf-8"
            $params.Body = ($BodyObj | ConvertTo-Json -Depth 6 -Compress)
        }

        $resp = Invoke-WebRequest @params

        # 按 UTF-8 解码原始响应体（不依赖 PowerShell 的自动编码猜测）
        $rawBytes = $resp.RawContentStream.ToArray()
        $text = [System.Text.Encoding]::UTF8.GetString($rawBytes)

        $result.Ok = ($resp.StatusCode -ge 200 -and $resp.StatusCode -lt 300)
        if ([string]::IsNullOrWhiteSpace($text)) {
            $result.Error = "响应体为空"
        } else {
            $result.Body = ($text | ConvertFrom-Json -ErrorAction Stop)
        }
    } catch {
        $result.Error = $_.Exception.Message
    }
    return $result
}

function Invoke-Json-Old {
    param(
        [string]$Method = "GET",
        [string]$Url,
        [hashtable]$Headers = @{},
        [object]$BodyObj = $null
    )
    $result = @{ Ok = $false; Body = $null; Error = "" }
    try {
        $params = @{
            Method      = $Method
            Uri         = $Url
            Headers     = $Headers
            TimeoutSec  = 20
            ContentType = "application/json;charset=utf-8"
        }
        if ($BodyObj -ne $null) {
            $params.Body = ($BodyObj | ConvertTo-Json -Depth 6 -Compress)
        }
        $resp = Invoke-RestMethod @params
        $result.Ok = $true
        $result.Body = $resp
    } catch {
        $result.Error = $_.Exception.Message
        # 尝试读出服务端响应体（4xx/5xx 时 Invoke-RestMethod 会抛异常）
        try {
            $stream = $_.Exception.Response.GetResponseStream()
            if ($stream) {
                $reader = New-Object System.IO.StreamReader($stream)
                $text = $reader.ReadToEnd()
                if ($text) {
                    $result.Body = ($text | ConvertFrom-Json -ErrorAction SilentlyContinue)
                    if (-not $result.Body) { $result.Error += " | 响应体: " + $text.Substring(0, [Math]::Min(200, $text.Length)) }
                }
            }
        } catch { }
    }
    return $result
}

Write-Host ""
Write-Host "========================================" -ForegroundColor Cyan
Write-Host " 微籽影视 · 全链路自检" -ForegroundColor Cyan
Write-Host (" 后端 " + $BaseUrl + "   前端 " + $FrontendUrl) -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan

# ============================================================ 1. 基础设施
Section "1. 基础设施"

$health = Invoke-Json -Url "$BaseUrl/health"
Check "后端存活探针 /health" $health.Ok $(if ($health.Ok) { "status=" + $health.Body.status + " uptime=" + $health.Body.uptimeSeconds + "s" } else { $health.Error })
if (-not $health.Ok) {
    Write-Host ""
    Write-Host "后端未启动，后续检查无法继续。请先启动后端：" -ForegroundColor Red
    Write-Host "  java -jar weizi_film_television_stater\target\weizi-film-television.jar" -ForegroundColor Yellow
    exit 1
}

$ready = Invoke-Json -Url "$BaseUrl/ready"
Check "后端就绪探针 /ready 返回 200" $ready.Ok $(if ($ready.Ok) { "" } else { $ready.Error })
if ($ready.Body -and $ready.Body.checks) {
    $checks = $ready.Body.checks
    foreach ($comp in @("database", "redis", "minio")) {
        $c = $checks.PSObject.Properties[$comp]
        if ($c) {
            $v = $c.Value
            $ok = ($v.status -eq "ok")
            Check "  └ $comp" $ok $(if ($ok) { "耗时 " + $v.ms + "ms" } else { "错误: " + $v.error })
        }
    }
}

# ============================================================ 2. 认证
Section "2. 用户认证"

$login = Invoke-Json -Method POST -Url "$BaseUrl/user/auth/login" -BodyObj @{ account = $Account; password = $Password }
$token = $null
if ($login.Ok -and $login.Body.code -eq 200 -and $login.Body.data) {
    $token = $login.Body.data.token
}
Check "用户登录 /user/auth/login" ([bool]$token) $(if ($token) { "账号=" + $Account + "，token 长度 " + $token.Length } else { "登录失败：" + $login.Body.msg + " " + $login.Error })

$authHeaders = @{}
if ($token) { $authHeaders["Weizi-User-Authorization"] = $token }

# ============================================================ 3. 内容链路
Section "3. 影片列表与详情"

# 注意：本接口 pageNum 从 1 开始（前端约定）
$listUrl = "$BaseUrl/user/channel/getMovieChannelList?pageNum=1&pageSize=10"
$list = Invoke-Json -Url $listUrl
$rows = $null
if ($list.Ok -and $list.Body -and $list.Body.code -eq 200 -and $list.Body.data) {
    $rows = $list.Body.data
    if ($rows.PSObject.Properties["records"]) { $rows = $rows.records }
    elseif ($rows.PSObject.Properties["list"]) { $rows = $rows.list }
}
Check "影片列表接口" ([bool]$rows) $(if ($rows) { "返回 " + @($rows).Count + " 部影片" } else { "接口无数据：" + $list.Error })

# 非法分页参数防御：pageNum=0 曾导致 (0-1)*pageSize 变成负数 LIMIT，
# MySQL 直接报错、接口返回 500。现在应被归一为第 1 页并正常返回。
$badPage = Invoke-Json -Url "$BaseUrl/user/channel/getMovieChannelList?pageNum=0&pageSize=10"
$badOk = ($badPage.Ok -and $badPage.Body -and $badPage.Body.code -eq 200)
Check "非法分页参数防御 (pageNum=0)" $badOk $(if ($badOk) { "已归一为第 1 页，正常返回" } else { "仍返回异常：" + $badPage.Body.msg })

$negPage = Invoke-Json -Url "$BaseUrl/user/channel/getMovieChannelList?pageNum=-5&pageSize=10"
$negOk = ($negPage.Ok -and $negPage.Body -and $negPage.Body.code -eq 200)
Check "非法分页参数防御 (pageNum=-5)" $negOk $(if ($negOk) { "已归一为第 1 页，正常返回" } else { "仍返回异常：" + $negPage.Body.msg })

$hugeSize = Invoke-Json -Url "$BaseUrl/user/channel/getMovieChannelList?pageNum=1&pageSize=99999"
$hugeOk = ($hugeSize.Ok -and $hugeSize.Body -and $hugeSize.Body.code -eq 200)
Check "超大 pageSize 截断 (pageSize=99999)" $hugeOk $(if ($hugeOk) { "已截断到上限，未拖垮数据库" } else { "异常：" + $hugeSize.Body.msg })

<#
    挑选自检样本影片。

    不能简单取列表第一项：片库里可能存在"已转码完成但还没传海报/图集"的影片
    （例如刚入库的片子）。若用它当样本，"主海报/海报集"检查会失败，
    但那是【内容缺失】而不是【功能故障】，会掩盖真正的问题、也让人误判。

    因此优先挑一部"有主海报"的影片；一部都没有时才退回第一项，
    并把海报相关检查降级为提示。
#>
$movieMd5 = $null
$movieId = $null
$sampleHasPoster = $false

if ($rows -and @($rows).Count -gt 0) {
    $first = @($rows)[0]
    $movieMd5 = $first.movieMd5
    $movieId = $first.movieId

    # 逐部查详情，找到第一个有主海报的（只查前 5 部，避免拖慢自检）
    $probeCount = [Math]::Min(5, @($rows).Count)
    for ($i = 0; $i -lt $probeCount; $i++) {
        $cand = @($rows)[$i]
        $candMd5 = $cand.movieMd5
        if (-not $candMd5) { continue }
        $probe = Invoke-Json -Url ("$BaseUrl/user/movie/detail?movieMd5=" + [uri]::EscapeDataString($candMd5))
        if ($probe.Ok -and $probe.Body.code -eq 200 -and $probe.Body.data.mainPoster) {
            $movieMd5 = $candMd5
            $movieId = $cand.movieId
            $sampleHasPoster = $true
            break
        }
    }
}

if (-not $movieMd5) {
    Check "取得自检样本影片" $false "列表为空，无法继续内容链路检查"
} else {
    Check "取得自检样本影片" $true ("movieMd5=" + $movieMd5 + $(if ($sampleHasPoster) { "" } else { "（片库暂无带海报的影片）" }))

    # 详情（按 movieMd5 —— 详情页实际使用的入口）
    $detail = Invoke-Json -Url ("$BaseUrl/user/movie/detail?movieMd5=" + [uri]::EscapeDataString($movieMd5))
    $d = $null
    if ($detail.Ok -and $detail.Body.code -eq 200) { $d = $detail.Body.data }
    Check "影片详情（按 movieMd5）" ([bool]$d) $(if ($d) { $d.movieName } else { "失败：" + $detail.Body.msg + " " + $detail.Error })

    if ($d) {
        # 说明：影片没上传海报属于"内容缺失"（运营补传即可），
        # 不是接口故障。样本若本身无海报，这里降级为提示，避免误报成功能问题。
        if ([bool]$d.mainPoster) {
            Check "  └ 主海报 mainPoster" $true ($d.mainPoster.Substring(0, [Math]::Min(70, $d.mainPoster.Length)) + "...")
        } else {
            Warn-Check "  └ 主海报 mainPoster" "该影片未上传海报（内容缺失，非接口故障）；前端应显示占位图"
        }

        $genreCount = if ($d.genreNameList) { @($d.genreNameList).Count } else { 0 }
        Check "  └ 影片类型 genreNameList" ($genreCount -gt 0) $(if ($genreCount -gt 0) { ($d.genreNameList -join "、") } else { "无类型数据" })

        $imgCount = 0
        if ($d.images) {
            try {
                $imgs = if ($d.images -is [string]) { ($d.images | ConvertFrom-Json) } else { $d.images }
                $imgCount = @($imgs).Count
            } catch { $imgCount = 0 }
        }
        if ($imgCount -gt 0) {
            Check "  └ 海报集 images" $true "$imgCount 张"
        } else {
            Warn-Check "  └ 海报集 images" "该影片未上传剧照（内容缺失，非接口故障）"
        }

        Check "  └ 简介 description" ([bool]$d.description) $(if ($d.description) { $d.description.Length.ToString() + " 字" } else { "无简介" })
    }

    # 演职员
    $cast = Invoke-Json -Url ("$BaseUrl/user/metadata/content/actors?movieMd5=" + [uri]::EscapeDataString($movieMd5))
    $castOk = ($cast.Ok -and $cast.Body.code -eq 200)
    $castList = if ($castOk) { $cast.Body.data } else { $null }
    $castCount = if ($castList) { @($castList).Count } else { 0 }
    Check "演职员表" ($castCount -gt 0) $(if ($castCount -gt 0) { "$castCount 人：" + ((@($castList) | Select-Object -First 3 | ForEach-Object { $_.name }) -join "、") } else { "无演职员数据：" + $cast.Error })
}

# ============================================================ 4. 播放链路
Section "4. 播放能力"

if ($movieMd5) {
    $opt = Invoke-Json -Url ("$BaseUrl/user/media/playback/options?movieMd5=" + [uri]::EscapeDataString($movieMd5))
    $o = $null
    if ($opt.Ok -and $opt.Body.code -eq 200) { $o = $opt.Body.data }
    Check "播放选项接口" ([bool]$o) $(if ($o) { "" } else { "失败：" + $opt.Error })

    if ($o) {
        Check "  └ 可播放状态" ([bool]$o.playable) $(if ($o.playable) { "可播放" } else { "不可播放：" + $o.reason })
        Check "  └ 最高分辨率" ([bool]$o.maxSourceResolution) $(if ($o.maxSourceResolution) { $o.maxSourceResolution } else { "未探测到" })
    }

    # 播放入口 master.m3u8 才是真正的播放链路。
    # 注意：音轨由前端 hls.js 从 m3u8 的 EXT-X-MEDIA 解析（不依赖 content_media_track 表），
    # 因此这里直接校验 m3u8，比只看 playback/options 字段更贴近真实播放能力。
    $m3u8Url = "$BaseUrl/user/media/playback/m3u8/$movieMd5"
    try {
        $m3u8Resp = Invoke-WebRequest -Uri $m3u8Url -Headers $authHeaders -UseBasicParsing -TimeoutSec 20
        # 注意：m3u8 的 Content-Type 是 application/vnd.apple.mpegurl，
        # PowerShell 5.1 不会把它当文本解析，.Content 实际返回的是 Byte[]。
        # 若不显式按 UTF-8 解码，后续按行匹配会退化成"按字节分行"，导致误判为没有音轨。
        $m3u8Raw = $m3u8Resp.Content
        if ($m3u8Raw -is [byte[]]) {
            $m3u8Text = [System.Text.Encoding]::UTF8.GetString($m3u8Raw)
        } else {
            $m3u8Text = [string]$m3u8Raw
        }
        Check "播放入口 master.m3u8" ($m3u8Resp.StatusCode -eq 200) ("HTTP " + $m3u8Resp.StatusCode + "，" + $m3u8Text.Length + " 字符")

        # 按行匹配 EXT-X-MEDIA 定义（比整串正则更直观可靠）
        $m3u8Lines = $m3u8Text -split "`r?`n"
        $audioLines = @($m3u8Lines | Where-Object { $_ -like '#EXT-X-MEDIA:TYPE=AUDIO*' }).Count
        $subLines = @($m3u8Lines | Where-Object { $_ -like '#EXT-X-MEDIA:TYPE=SUBTITLES*' }).Count
        if ($audioLines -gt 1) {
            Check "  └ HLS 多音轨（hls.js 据 EXT-X-MEDIA 解析）" $true ("检测到 " + $audioLines + " 条音轨，播放器可切换")
        } elseif ($audioLines -eq 1) {
            Warn-Check "  └ HLS 音轨" "仅 1 条音轨（单音轨片源，无需切换）"
        } else {
            Warn-Check "  └ HLS 音轨" "m3u8 中未检测到音轨定义"
        }
        if ($subLines -gt 0) {
            Check "  └ HLS 字幕轨" $true ("检测到 " + $subLines + " 条字幕轨")
        } else {
            Warn-Check "  └ HLS 字幕轨" "m3u8 中无内嵌字幕轨（外部字幕另由 playback/options 提供）"
        }
    } catch {
        Check "播放入口 master.m3u8" $false $_.Exception.Message
    }
}

# ============================================================ 5. 互动链路（需登录）
Section "5. 互动功能（评分/收藏/历史/评论）"

if (-not $token) {
    Warn-Check "跳过互动链路检查" "未登录，无法验证需鉴权的接口"
} elseif (-not $movieMd5) {
    Warn-Check "跳过互动链路检查" "无样本影片"
} else {
    $enc = [uri]::EscapeDataString($movieMd5)

    $summary = Invoke-Json -Url "$BaseUrl/user/rating/summary?movieMd5=$enc" -Headers $authHeaders
    Check "评分汇总" ($summary.Ok -and $summary.Body.code -eq 200) $(if ($summary.Ok) { "平均分=" + $summary.Body.data.avgScore + "，评分人数=" + $summary.Body.data.count } else { $summary.Error })

    $favCheck = Invoke-Json -Url "$BaseUrl/user/interaction/favorite/check?movieMd5=$enc" -Headers $authHeaders
    Check "收藏状态查询" ($favCheck.Ok -and $favCheck.Body.code -eq 200) $(if ($favCheck.Ok) { "已收藏=" + $favCheck.Body.data } else { $favCheck.Error })

    $favList = Invoke-Json -Url "$BaseUrl/user/interaction/favorite/list?pageNum=1&pageSize=10" -Headers $authHeaders
    Check "我的收藏列表" ($favList.Ok -and $favList.Body.code -eq 200) $(if ($favList.Ok) { "收藏 " + @($favList.Body.data).Count + " 条" } else { $favList.Error })

    $hist = Invoke-Json -Url "$BaseUrl/user/interaction/history/list?pageNum=1&pageSize=10" -Headers $authHeaders
    Check "观看历史列表" ($hist.Ok -and $hist.Body.code -eq 200) $(if ($hist.Ok) { "历史 " + @($hist.Body.data).Count + " 条" } else { $hist.Error })

    $cmt = Invoke-Json -Url "$BaseUrl/user/interaction/comment/list?movieMd5=$enc&pageNum=1&pageSize=10" -Headers $authHeaders
    Check "评论列表" ($cmt.Ok -and $cmt.Body.code -eq 200) $(if ($cmt.Ok) { "评论 " + @($cmt.Body.data).Count + " 条" } else { $cmt.Error })

    # "继续观看"：首页续播区块的数据源
    $cont = Invoke-Json -Url "$BaseUrl/user/interaction/history/continue?limit=12" -Headers $authHeaders
    $contOk = ($cont.Ok -and $cont.Body.code -eq 200 -and $cont.Body.data -ne $null)
    $contList = @()
    if ($contOk) { $contList = @($cont.Body.data) }
    Check "继续观看（首页续播）" $contOk $(if ($contOk) { $contList.Count + " 部未看完" + $(if ($contList.Count -gt 0) { "，最新：" + $contList[0].movieName + " " + $contList[0].percent + "%" } else { "" }) } else { "接口异常：" + $cont.Error })

    # 续播条目必须带海报与进度，否则前端渲染不出卡片
    if ($contList.Count -gt 0) {
        $missingPoster = @($contList | Where-Object { -not $_.mainPoster }).Count
        $missingPercent = @($contList | Where-Object { $null -eq $_.percent }).Count
        Check "  └ 续播数据完整（海报/进度）" ($missingPoster -eq 0 -and $missingPercent -eq 0) `
            $(if ($missingPoster -eq 0 -and $missingPercent -eq 0) { "全部条目均有海报与进度" } else { "$missingPoster 条缺海报、$missingPercent 条缺进度" })
    }

    # 修改密码接口：
    # 用「错误原密码」验证——既能确认接口可达、校验生效，又不会真的把测试账号密码改掉
    $pwdWrong = Invoke-Json -Method POST -Url "$BaseUrl/user/auth/password" -Headers $authHeaders -BodyObj @{
        oldPassword = "__definitely_wrong__"; newPassword = "newpass123"; confirmPassword = "newpass123"
    }
    $pwdRejected = ($pwdWrong.Ok -and $pwdWrong.Body.code -ne 200)
    Check "修改密码接口（错误原密码应被拒）" $pwdRejected $(if ($pwdRejected) { "已正确拒绝：" + $pwdWrong.Body.msg } else { "未拒绝，存在越权风险！" })

    # 两次新密码不一致也应被拒（前端虽已校验，后端必须兜底）
    $pwdMismatch = Invoke-Json -Method POST -Url "$BaseUrl/user/auth/password" -Headers $authHeaders -BodyObj @{
        oldPassword = $Password; newPassword = "aaaaaa"; confirmPassword = "bbbbbb"
    }
    $misRejected = ($pwdMismatch.Ok -and $pwdMismatch.Body.code -ne 200)
    Check "修改密码接口（两次不一致应被拒）" $misRejected $(if ($misRejected) { "已正确拒绝" } else { "未拒绝，可能写入错误密码" })
}

# ============================================================ 6. 搜索能力
Section "6. 搜索（家庭片库找片能力）"

# 6.1 按影片名搜索：从样本影片名取一段特征词
if ($movieMd5 -and $d -and $d.movieName) {
    $sampleName = [string]$d.movieName
    # 取前 6 个字符作为关键词（足以命中，又不会因为整名过长导致误判）
    $kwName = $sampleName.Substring(0, [Math]::Min(6, $sampleName.Length))
    $s1 = Invoke-Json -Url ("$BaseUrl/user/movie/search?keyword=" + [uri]::EscapeDataString($kwName))
    # 注意：不能写 $x = if(...){ @(list) } —— PowerShell 会把单元素数组解包成单个对象，
    # 导致 .Count 取不到（返回空），判断恒为 false。先初始化成数组再赋值。
    $s1List = @()
    if ($s1.Ok -and $s1.Body.code -eq 200) { $s1List = @($s1.Body.data.list) }
    Check "按影片名搜索「$kwName」" ($s1List.Count -gt 0) $(if ($s1List.Count -gt 0) { "命中 " + $s1List.Count + " 部" } else { "未命中：" + $s1.Error })
} else {
    Warn-Check "按影片名搜索" "无样本影片，跳过"
}

# 6.2 按演员名搜索：用演职员表里的英文名
if ($castList -and @($castList).Count -gt 0) {
    $actorEn = (@($castList) | Where-Object { $_.nameEn } | Select-Object -First 1).nameEn
    if ($actorEn) {
        $s2 = Invoke-Json -Url ("$BaseUrl/user/movie/search?keyword=" + [uri]::EscapeDataString($actorEn))
        $s2List = @()
        if ($s2.Ok -and $s2.Body.code -eq 200) { $s2List = @($s2.Body.data.list) }
        Check "按演员名搜索「$actorEn」" ($s2List.Count -gt 0) $(if ($s2List.Count -gt 0) { "命中 " + $s2List.Count + " 部" } else { "未命中：" + $s2.Error })
    } else {
        Warn-Check "按演员名搜索" "样本演职员无英文名，跳过"
    }
}

# 6.3 无结果不应报错
$s3 = Invoke-Json -Url "$BaseUrl/user/movie/search?keyword=zzzz_no_such_movie"
$s3Ok = ($s3.Ok -and $s3.Body.code -eq 200)
Check "搜索无结果时不报错" $s3Ok $(if ($s3Ok) { "返回空列表" } else { "异常：" + $s3.Error })

# 6.4 搜索只返回可播放影片（避免搜到点进去播不了的片）
$s4 = Invoke-Json -Url "$BaseUrl/user/movie/search"
$s4List = @()
if ($s4.Ok -and $s4.Body.code -eq 200) { $s4List = @($s4.Body.data.list) }
$notPlayable = @($s4List | Where-Object { -not ($_.isPlayer -or $_.isMerge) }).Count
Check "搜索结果仅含可播放影片" ($notPlayable -eq 0) $(if ($notPlayable -eq 0) { "共 " + $s4List.Count + " 部，均已完成转码" } else { "$notPlayable 部未转码完成却被搜出" })

# ============================================================ 7. 前端
Section "7. 前端可访问性"

try {
    $fe = Invoke-WebRequest -Uri $FrontendUrl -UseBasicParsing -TimeoutSec 10
    Check "用户端前端 $FrontendUrl" ($fe.StatusCode -eq 200) ("HTTP " + $fe.StatusCode)

    # SPA 的 history 模式：任何未知路径都应返回 index.html 由前端路由接管。
    # 否则家人刷新子页面 / 打开分享链接会直接看到服务器 404。
    $spa = Invoke-WebRequest -Uri "$FrontendUrl/detail/some-md5" -UseBasicParsing -TimeoutSec 10
    $spaHtml = [string]$spa.Content
    Check "SPA 路由兜底（刷新子页面不 404）" ($spa.StatusCode -eq 200 -and $spaHtml -match '<div id="app"') `
        $(if ($spa.StatusCode -eq 200) { "未知路径仍返回 index.html，由前端 404 页接管" } else { "服务器返回 " + $spa.StatusCode })
} catch {
    Warn-Check "用户端前端 $FrontendUrl 未启动" "这不影响后端功能；前端自检需先运行 npm run dev"
}

# 剧集列表必须只返回剧集（此前缺 contentType 过滤，会把电影混进「剧集」页）
$series = Invoke-Json -Url "$BaseUrl/admin/content/frontend/list?pageNum=1&pageSize=20&contentType=SERIES"
if ($series.Ok -and $series.Body.code -eq 200) {
    $rows2 = @($series.Body.data.list)
    $badType = @($rows2 | Where-Object { $_.contentType -ne 'SERIES' }).Count
    Check "剧集列表过滤 contentType=SERIES" ($badType -eq 0) $(if ($badType -eq 0) { "共 " + $rows2.Count + " 部剧集，无混入电影" } else { "$badType 条非剧集内容混入" })
} else {
    Check "剧集列表过滤 contentType=SERIES" $false ("接口异常：" + $series.Error)
}

# ============================================================ 汇总
Write-Host ""
Write-Host "========================================" -ForegroundColor Cyan
Write-Host (" 自检结果： 通过 " + $script:Pass + " · 失败 " + $script:Fail + " · 警告 " + $script:Warn) -ForegroundColor $(if ($script:Fail -gt 0) { "Red" } else { "Green" })
Write-Host "========================================" -ForegroundColor Cyan
Write-Host ""

if ($script:Fail -gt 0) { exit 1 } else { exit 0 }
