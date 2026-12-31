#!/system/bin/sh
# q2touch_manual.sh
# Manual, no-Magisk re-implementation of the q2touch_on_q3 boot sequence.
# Run as root (adb shell su -c 'sh /data/local/tmp/q2touch_manual.sh')
# AFTER every reboot. Requires libtrackingengines_patched.so already pushed
# to /data/local/tmp (see steps 2-3 in chat).

set -e

TARGET=/odm/lib64/libtrackingengines.so
PATCHED=/data/local/tmp/libtrackingengines_patched.so
SENSORS_SVC=vendor.oculus.sensors-hal-1-0   # check `ps -A | grep -i sensor` if this doesn't match on your unit
TRACK_SVC=trackingservice

log() { echo "[q2touch] $1"; }

# --- sanity checks ---
[ "$(id -u)" = "0" ] || { echo "Must run as root"; exit 1; }
[ -f "$PATCHED" ] || { echo "Missing $PATCHED - pull/patch/push it first"; exit 1; }
[ -f "$TARGET" ] || { echo "Missing $TARGET - wrong device/path?"; exit 1; }

# --- skip if already mounted (idempotent re-run) ---
if mount | grep -q "on $TARGET "; then
  log "already bind-mounted, skipping mount step"
else
  CTX=$(ls -Zd "$TARGET" | awk '{print $1}')
  log "target context: $CTX"
  chcon "$CTX" "$PATCHED" 2>/dev/null || log "WARNING: chcon failed, continuing anyway"
  chown 0:0 "$PATCHED"
  chmod 0644 "$PATCHED"

  log "bind-mounting patched library over $TARGET"
  mount --bind "$PATCHED" "$TARGET"

  log "restarting sensors HAL + trackingservice to reload the patched library"
  setprop ctl.restart "$SENSORS_SVC"
  sleep 2
  setprop ctl.restart "$TRACK_SVC"
  sleep 3
fi

# --- verify the services actually came back up ---
for svc in "$SENSORS_SVC" "$TRACK_SVC"; do
  state=$(getprop "init.svc.$svc")
  log "$svc state: $state"
  if [ "$state" != "running" ]; then
    log "WARNING: $svc not running - check logcat before pairing"
  fi
done

# --- properties (order matters: fw-update/fw-check should already be live
#     from before service start on next boot; freepair last, gate opens now) ---
setprop persist.ovr.skipctrlfwupdate 1
setprop persist.vendor.syncbosshal.disable_fw_version_check true
setprop persist.ovr.tracking.freepair 1
setprop debug.q2touch.state "armed: manual (no-Magisk) mount + props set"

log "done. Try pairing the Quest 2 controllers now."
log "Remember: unpair or pull batteries before your NEXT reboot."
