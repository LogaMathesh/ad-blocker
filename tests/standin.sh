# Exercises the ad skipper on the virtual phone. Needs the stand-in app and the skipper turned on.
unset DEVICE; . tests/phone.sh
up() { phone shell input swipe 540 1700 540 600 150; }; down() { phone shell input swipe 540 700 540 1800 150; }
phone shell am force-stop com.nis.app; since=$(phone shell date +%s.000 | tr -d '\r'); mark() { echo "== $1"; phone shell log -t StandIn "== $1"; }
phone shell am start -n com.nis.app/.StandInActivity >/dev/null; sleep 4
mark "swipe up twice: should pass both ads"; up; sleep 4.5; up; sleep 4
mark "swipe back to the sponsored card: should stay on it"; down; sleep 6
mark "swipe up 3 times: should pass the last ad"; up; sleep 2.5; up; sleep 2.5; up; sleep 4.5
phone logcat -d -v time -T "$since" -s StandIn:V AdSkipper:D | grep -v beginning | cut -c7-14,19-130
