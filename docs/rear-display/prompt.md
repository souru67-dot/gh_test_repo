# 背面ディスプレイ用 GenAI アプリ「KOYOMI REAR」プロンプト

Xiaomi 18 Pro シリーズの背面ディスプレイ用ミニアプリ(GenAI アプリ)を作るためのプロンプトです。
下の「コピー用プロンプト」をそのまま貼り付けて使います。見た目の目標は `night.png` / `ember.png`。

---

## コピー用プロンプト

```
背面ディスプレイ用の「KOYOMI REAR」というミニアプリを作ってください。
LED のドット表示を思わせる、道具のように端正なダッシュボードです。

【画面と配置】
・横長の背面ディスプレイ全体を使う。左側の約38%はカメラがあるので何も置かない(背景色のみ)。
・内容はすべて右側62%に置き、上下左右に5%程度の余白を取る。
・サイズは画面の幅・高さに対する割合(vw/vh)で指定し、どの解像度でも同じ比率で収まるようにする。
・上段:左上に小さく「■ KOYOMI」、右上に小さく「REAR 01」(字間を広めに、薄い色)。
  その下に大きなドット時計「HH:MM」(24時間表記、時は常に2桁)。
・時計の下に、内容エリアの幅いっぱいの細い横線(1px、薄い色)。
・下段を細い縦線で左右に分ける。
  左:日付「12.07 MON」/ 天気 / 降水確率 / バッテリー
  右:月カレンダー

【ドット時計】
・数字は 5×7 の丸ドットで描く(SVG か canvas の円)。点灯ドットはテーマの文字色、
  消灯ドットも同じ位置に薄く描いて LED パネルのように見せる。
・コロンは縦2つのドット(上から3段目と5段目)。
・1分ごとに、分が変わった瞬間に更新する(秒の表示や点滅はしない)。

【文字】
・数字と英字は Google Fonts の「Doto」(太さ700)を使う。読み込めない場合は等幅フォント。
・日付は「MM.DD 曜日」の形(例: 12.07 MON)。

【天気】
・7×7 のドットで描いた天気アイコン(晴れ・くもり・雨・雪・雷)+現在の気温を大きく「16°」、
  その下に小さく「H 18°  L 9°」(今日の最高・最低)、さらに下に「RAIN 20%」(今日の降水確率)。
・アイコンは点灯ドットだけ描く(消灯ドットは描かない)。

【バッテリー】
・「BAT」の小さなラベル+10個のドットのメーター(残量10%ごとに1個点灯)+「61%」。
・navigator.getBattery が使えない場合はバッテリー欄ごと非表示にする。

【カレンダー】
・見出し「‹  DEC 2026  ›」、曜日「S M T W T F S」、日付のグリッド。
・今日の日付は塗りつぶした円に、背景色の数字で表示。土日の数字は薄い色。
・月送り:カレンダー部分を左右にスワイプ、または「‹」「›」をタップで前月・翌月へ。
  月名をタップすると今月に戻る。今月以外を表示中は、今日の丸を出さない。

【テーマ(タップで切り替え)】
・カレンダー以外の場所をタップすると、次の2テーマを交互に切り替える。
  選んだテーマは localStorage に保存し、次回も同じテーマで開く。
  1. 夜(既定): 背景 #0E0E0E、文字とドット #F2711C、消灯ドット rgba(242,113,28,0.13)、
     線と補助文字 rgba(242,113,28,0.22〜0.45)
  2. 橙: 背景 #E0773A、文字とドット #141414、消灯ドット rgba(0,0,0,0.11)、
     線と補助文字 rgba(0,0,0,0.18〜0.42)
・切り替えは 0.3秒のフェードで。

【天気データについての厳守事項】
1. ダミーデータの禁止:「固定値やサンプルの気温は絶対に書かないこと」
2. 位置情報の取得方法:「ブラウザ標準の navigator.geolocation で端末の現在地(緯度・経度)を取得すること」
3. 天気データの取得先:「APIキー不要の Open-Meteo API (api.open-meteo.com)へ取得した緯度・経度を渡して
   リアルタイムの天気と気温を fetch すること」
・リクエスト例:
  https://api.open-meteo.com/v1/forecast?latitude={緯度}&longitude={経度}&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1
・weather_code は WMO の天気コードとしてアイコンに対応させる
  (0〜1=晴れ、2〜3と45〜48=くもり、51〜67と80〜82=雨、71〜77と85〜86=雪、95〜99=雷)。
・30分ごとに更新する。取得できたデータは localStorage に保存し、取得に失敗したときは
  保存済みの値を表示する。保存済みの値もない場合は「--°」と表示する(数値をでっち上げない)。

【常時表示(AOD)でも更新し続ける】
・背面ディスプレイが常時表示(AOD・省電力の暗い表示)になっている間も、時計・日付・カレンダーの
  「今日」・バッテリー・天気が更新され続けるようにする。
・時刻は毎回 new Date() から計算し直す(カウンタを足していく方式にしない)。
  requestAnimationFrame には頼らず、次の分の切り替わりまでの残り時間で setTimeout を張り直す方式にする。
・visibilitychange / pageshow / focus / resume のイベントで画面に戻ったときは、すぐに全体を描き直し、
  タイマーも張り直す(スリープ中に止まっていても、表示された瞬間に正しい時刻になるように)。
・日付が変わったら、カレンダーの「今日」と日付表示も自動で切り替える。
・天気は AOD 中も30分ごとに更新し、復帰時に前回の取得から30分以上たっていればすぐ取り直す。
・焼き付き防止のため、AOD 中(または画面が暗いとき)は消灯ドットを描かず、
  全体を1分ごとに数ピクセルずつ上下左右へずらす。

【その他】
・余計な装飾・影・グラデーションは使わない。細い線と小さな正方形の印だけでまとめる。
・背面ディスプレイの電池消費を抑えるため、アニメーションはテーマ切り替えのフェード以外に使わない。
```

---

## 短縮版(文字数制限がある場合)

```
背面ディスプレイ用ミニアプリ「KOYOMI REAR」。左38%はカメラのため空ける。右側に、5×7丸ドットの大きな24時間時計(消灯ドットを薄く描くLED風)、その下に細線で区切って、左に日付「12.07 MON」(Doto フォント)・7×7ドットの天気アイコン+現在気温+最高/最低+降水確率・10ドットのバッテリーメーター、右に月カレンダー(今日は塗りの丸、土日は薄く、左右スワイプか‹ ›で月送り、月名タップで今月へ)。カレンダー以外をタップで「夜:背景#0E0E0E/文字#F2711C」と「橙:背景#E0773A/文字#141414」を切替え、localStorageに保存。天気は 1.固定値やサンプルの気温は絶対に書かない 2.navigator.geolocationで緯度経度を取得 3.APIキー不要のOpen-Meteo(api.open-meteo.com)にcurrent=temperature_2m,weather_code と daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max をfetch。30分ごとに更新、失敗時は保存値、無ければ「--°」。装飾は細い線と小さな正方形の印だけ。常時表示(AOD)中も更新し続けること:時刻は毎回new Date()から計算し、次の分までのsetTimeoutで更新、visibilitychange/pageshow/focusで即座に描き直す。AOD中は消灯ドットを描かず、焼き付き防止に1分ごと数pxずらす。
```

## 英語・短縮版

```
Rear-display mini app "KOYOMI REAR". Keep the left 38% empty (camera). Right side: large 24h clock in 5x7 round dots (draw unlit dots faintly, LED style); below a thin rule, left column: date "12.07 MON" (Doto font), 7x7-dot weather icon + current temp + today's high/low + rain chance, 10-dot battery meter; right column: month calendar (today = filled circle, weekends dimmed; swipe left/right or tap < > to change month, tap month name to return). Tap outside the calendar to toggle themes "Night: bg #0E0E0E, text #F2711C" / "Ember: bg #E0773A, text #141414", saved in localStorage. Weather: 1) never hardcode sample temps; 2) get lat/lon via navigator.geolocation; 3) fetch keyless Open-Meteo (api.open-meteo.com) current=temperature_2m,weather_code & daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max; refresh every 30 min, on failure show cached values, else "--°". Keep updating in always-on display: compute time from new Date() each time, setTimeout to the next minute, redraw on visibilitychange/pageshow/focus; in AOD skip unlit dots and shift a few px each minute. Only thin rules and small squares as decoration.
```

## 短縮版 v2(配置バランス・視認性を改善)

英語:

```
Rear-display mini app "KOYOMI REAR". Left 40% stays empty (camera). Content box: x 41-96%, y 7-93%. No frames, corner dots, theme labels or extra captions.
TOP (y 7-36%): 24h clock HH:MM in 5x7 round dots, width = full content box, unlit dots faint (LED).
Thin 1px rule at y 40%.
BOTTOM (y 45-93%), two columns, no divider:
- Left (x 41-64%): date "12.07 MON" (Doto, 6.5vh); below, 7x7-dot weather icon (10vh) + temp "16°" (9vh); then "H18° L9° ☂20%" (4vh); battery at bottom: 10 dots + "61%" (4vh).
- Right (x 67-96%): month calendar, Sunday first "S M T W T F S" (3.2vh), dates 4.2vh, header "< DEC 2026 >" (4.2vh); today = filled circle; weekends 60% opacity; 6-week months shrink rows to fit. Swipe or tap < > to change month, tap month name for today.
DATE MUST BE CORRECT: month = getMonth()+1, weekday from getDay(), English labels only.
Min text 3.2vh, secondary text opacity >=0.6, everything inside the screen.
Tap outside calendar: toggle Night (bg #0E0E0E / #F2711C) and Ember (bg #E0773A / #141414), save in localStorage.
Weather: never hardcode values; navigator.geolocation lat/lon; fetch keyless api.open-meteo.com current=temperature_2m,weather_code, daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max, timezone=auto; refresh 30 min; on failure use cache, else hide the weather row and show "NO WEATHER" small.
Battery: if navigator.getBattery is unavailable, hide the battery row (never show 0%).
Keep updating in always-on display: time from new Date(), setTimeout to next minute, redraw on visibilitychange/pageshow/focus.
```

日本語:

```
背面ディスプレイ用ミニアプリ「KOYOMI REAR」。左40%はカメラのため空ける。内容は x41〜96%・y7〜93% に収める。枠線・四隅の点・テーマ名・補助ラベルは付けない。
上段(y7〜36%):5×7丸ドットの24時間時計 HH:MM、幅は内容エリアいっぱい、消灯ドットは薄く(LED風)。
y40%に1pxの細い横線。
下段(y45〜93%)は左右2列、区切り線なし:
・左(x41〜64%):日付「12.07 MON」(Doto、6.5vh)。その下に7×7ドットの天気アイコン(10vh)+気温「16°」(9vh)、次に「H18° L9° ☂20%」(4vh)、最下部にバッテリー:10ドット+「61%」(4vh)。
・右(x67〜96%):月カレンダー、日曜始まり「S M T W T F S」(3.2vh)、日付4.2vh、見出し「< DEC 2026 >」(4.2vh)。今日は塗りの丸、土日は不透明度60%、6週の月は行を縮めて収める。スワイプか< >で月送り、月名タップで今月へ。
日付は必ず正しく:月は getMonth()+1、曜日は getDay() から。表記は英語のみ。
文字は最小3.2vh、補助文字の不透明度は0.6以上、すべて画面内に収める。
カレンダー以外をタップで「夜:背景#0E0E0E/文字#F2711C」⇔「橙:背景#E0773A/文字#141414」、localStorageに保存。
天気:固定値は絶対に書かない。navigator.geolocationで緯度経度を取得し、APIキー不要の api.open-meteo.com に current=temperature_2m,weather_code、daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max、timezone=auto をfetch。30分ごとに更新、失敗時は保存値、無ければ天気行を隠し小さく「NO WEATHER」。
バッテリー:navigator.getBattery が使えなければバッテリー行ごと隠す(0%を出さない)。
常時表示でも更新:時刻は毎回new Date()から、次の分までsetTimeout、visibilitychange/pageshow/focusで即描き直し。
```

## v3: ドットをやめたミニマル版(日本語・短縮)

見本: `v3_night.png` / `v3_ember.png`。天気はまず現在地(GPS)を試し、取れなければ保存済み→固定の緯度経度の順に使う。固定値は自分の地域に書き換える。画面の隅に位置の出どころと失敗コードが出るので原因を切り分けられる。

```
背面ディスプレイ用ミニアプリ「KOYOMI REAR」。常時表示でも上品で読みやすい、余白を活かしたミニマルなデザイン。ドット表現・枠線・装飾は使わない。左40%はカメラのため空け、内容は x41〜95%・y8〜92% に収める。
文字:細めのサンセリフ(Inter/Roboto、無ければ端末標準)、数字は等幅(tabular-nums)。表記は英語。
上段:左上に日付「TUE 08 DEC」(3.6vh・太め・字間広め)、右上に電池アイコン(細い枠+残量の塗り)と「61%」。その下に時刻「20:53」を特大で(30vh・細字300・字間を少し詰める、24時間表記)。
y48%に細い横線(不透明度30%)。
下段左(x41〜65%):線画の天気アイコン(晴/曇/雨/雪/雷、線幅細め)+気温「16°」(12vh・細字)、その下に「H 18° L 9°」「RAIN 20%」(3.6vh・補助色)。
下段右(x67〜95%):月カレンダー、見出し「‹ DEC 2026 ›」、曜日「S M T W T F S」(2.9vh・補助色)、日付3.9vh、今日は塗りの丸、土日は補助色。6週の月は行を詰めて収める。スワイプか‹ ›で月送り、月名タップで今月へ。
日付は必ず正しく:月は getMonth()+1、曜日は getDay()。
色(カレンダー以外のタップで切替、localStorage保存):夜=背景#0E0E0E/文字#F2711C、橙=背景#E0773A/文字#141414。補助色は文字色の不透明度62%。
天気:固定値の気温は絶対に書かない。まず navigator.geolocation.getCurrentPosition で現在地を取得(enableHighAccuracy:false、timeout:8000、maximumAge:1800000)。取得できたら緯度経度をlocalStorageに保存。失敗時は保存済みの緯度経度、それも無ければ緯度35.69・経度139.69を使う。fetch("https://api.open-meteo.com/v1/forecast?latitude={緯度}&longitude={経度}&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1")。30分ごとに更新し、成功した値はlocalStorageに保存。天気欄の隅に小さく位置の出どころ(GPS / SAVED / FIXED)と、位置取得の失敗コード(DENIED / UNAVAILABLE / TIMEOUT)を表示。天気の取得に失敗したら保存値、無ければ失敗理由(NETWORK / HTTP番号 / PARSE)を表示。
電池:navigator.getBatteryが使えなければ電池表示を隠す。
常時表示でも更新:時刻は毎回new Date()から計算、次の分までsetTimeout、visibilitychange/pageshow/focusで即描き直し。焼き付き防止に1分ごと全体を数pxずらす。
```

## うまくいかないときの追記例

- 天気が出ない → 「位置情報の許可を求めるダイアログを出し、拒否された場合は『LOCATION OFF』と表示すること」
- 文字が大きすぎてはみ出す → 「すべての要素が画面内に収まるよう、時計の高さを画面の高さの32%以内にすること」
- 常時表示中に時計が止まる → 「画面が暗い状態でも1分ごとに更新し、表示に戻った瞬間(visibilitychange・pageshow)に必ず現在時刻で描き直すこと」
- カレンダーが6週の月で詰まる → 「6週ある月は行の高さを自動で縮めて収めること」
