#!/system/bin/sh
# postinstall: the app keeps the web engine's profile (sign-ins and cookies, in engine/) in
# /data/nemesis/youtube and its log in /data/nemesis/logs/deflight.youtube, outside its Android data, so they stay when NEMESIS
# updates the app (an update uninstalls the old version first). Make both folders and give them to the
# app (a reinstall can give it a new user id). The app needs to pass through /data/nemesis and
# /data/nemesis/logs to reach them: only the "search" (x) bit for others is added, never read.
# Toolbox and mksh only: the owner and modes come from ls -ld.
export PATH=/data/nemesis/bin:/sbin:/vendor/bin:/system/sbin:/system/bin:/system/xbin
APP=/data/data/com.deflight.youtube
[ -d "$APP" ] || exit 0
set -- $(ls -ld "$APP")
OWNER=$2
GROUP=$3

perm() {
    n=0
    case "$1" in r*) n=$((n+4)) ;; esac
    case "$1" in ?w*) n=$((n+2)) ;; esac
    case "$1" in ??[xst]) n=$((n+1)) ;; esac
    print -r -- $n
}

# let others pass through a folder (o+x), keeping its other bits
traverse() {
    set -- $(ls -ld "$1") "$1"
    m=$1
    eval d=\${$#}
    o=$(perm "${m:7:3}")
    case $o in 1|3|5|7) return ;; esac
    chmod "$(perm "${m:1:3}")$(perm "${m:4:3}")$((o+1))" "$d"
}

# give a folder and everything in it to the app (toolbox chown has no -R)
chownr() {
    typeset f
    for f in "$1"/* "$1"/.[!.]*; do
        [ -e "$f" ] || [ -L "$f" ] || continue
        chown "$OWNER:$GROUP" "$f"
        if [ -d "$f" ] && [ ! -L "$f" ]; then chownr "$f"; fi
    done
}

own() {
    mkdir -p "$1"
    chown "$OWNER:$GROUP" "$1"
    chmod 700 "$1"
    chownr "$1"
    restorecon -R "$1" >/dev/null 2>&1
}

mkdir -p /data/nemesis/logs
traverse /data/nemesis
traverse /data/nemesis/logs
own /data/nemesis/youtube
own /data/nemesis/logs/deflight.youtube
exit 0
