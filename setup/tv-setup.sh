# Runs on the TV box, started by clean-launcher.bat
P=dev.cleanlauncher.bar
S=$P/$P.Bar
OLD=dev.cleanlauncher.tv
OLDS=$OLD/$OLD.HomeKeys
TEST=dev.cleanlauncher.hometest
get() { settings get secure enabled_accessibility_services; }
has() { pm list packages "$1" | grep -qx "package:$1"; }
if [ "$1" = old ]; then
  for X in $TEST $OLD; do if has $X; then echo "$X: $(pm uninstall $X)"; fi; done
  echo "The older versions are gone."
  exit 0
fi
if [ "$1" = remove ]; then
  pm uninstall $P
  if has $OLD; then
    NOW=$(get)
    case "$NOW" in *"$OLDS"*) ;; ""|null) settings put secure enabled_accessibility_services $OLDS ;; *) settings put secure enabled_accessibility_services "$NOW:$OLDS" ;; esac
    settings put secure accessibility_enabled 1
    cmd package set-home-activity --user 0 $OLD/.MainActivity
    echo "The first Clean Launcher has the Home button again."
  else echo "Google TV home is back."; fi
  exit 0
fi
appops set $P ACCESS_RESTRICTED_SETTINGS allow 2>/dev/null
pm grant $P android.permission.READ_TV_LISTINGS 2>/dev/null
appops set $P REQUEST_INSTALL_PACKAGES allow 2>/dev/null # lets it update itself
cmd notification allow_listener $P/$P.Media
# Only one of our own versions may catch Home. Anything else on the list stays.
LIST=
for X in $(get | tr ':' ' '); do
  case "$X" in null|"$S"|"$OLDS"|$TEST/*) ;; *) LIST="$LIST$X:" ;; esac
done
settings put secure enabled_accessibility_services "$LIST$S"
settings put secure accessibility_enabled 1
cmd package set-home-activity --user 0 $P/.Home
sleep 2
am start -n $P/.Home >/dev/null
echo "Model: $(getprop ro.product.model)  Android $(getprop ro.build.version.release)"
echo "Button access: $(get)"
echo "Home app: $(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -n 1)"
