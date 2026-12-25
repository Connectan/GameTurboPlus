#!/bin/bash
# 使い方: test_popup.sh  各アプリを形ごとに開き、実際のモード・範囲・縮小率を表示する（画面は撮らない）
A="${ADB:-adb}"
show(){ $A shell dumpsys activity activities | tr -d '\r' | awk -v p="$1" '/^ *\* Task\{/{on=index($0,":" p " ")>0; if(on&&!d){match($0,/mode=[^ ]*/);m=substr($0,RSTART,RLENGTH)}} on&&/mBounds=Rect/&&!d{match($0,/mBounds=Rect\([^)]*\)/);print "   " p, m, substr($0,RSTART,RLENGTH);d=1}'; }
open(){ $A shell am start -n com.connectan.gameturboplus/.PopupActivity --es app "$1" --ei shape $2 >/dev/null; sleep 2; echo "shape=$2"; show "${1%%/*}"; }
c(){ $A shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$1" | tr -d '\r' | tail -1; }
for p in com.google.android.calculator com.google.android.apps.translate com.spotify.music; do n=$(c $p); echo "== $n"; for s in 0 2 4; do open "$n" $s; done; done
echo "== 全画面で起動済み→ポップアップ"; n=$(c com.huawei.deskclock); $A shell am start -n "$n" >/dev/null; sleep 2; show com.huawei.deskclock; open "$n" 0
