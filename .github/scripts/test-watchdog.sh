#!/usr/bin/env bash
# Run a command with a watchdog that captures thread dumps while the
# command is still alive, then kills it — so a hung Gradle test run
# leaves EVIDENCE instead of a blank 60-minute timeout.
#
# v1.0.31 fix round 5 (CI runs #52-#54: testDebugUnitTest hung to the
# 60-min job timeout, no per-class output, no dump).
#
# WHY A WATCHDOG, NOT JUST step timeout-minutes
# ----------------------------------------------
# A step-level timeout-minutes kills the step process; by the time a
# later `if: always()` step runs, the Gradle test-worker JVM is already
# dead and there is nothing left to dump. The watchdog fires BEFORE the
# step timeout, while the worker is still alive: it dumps every JVM on
# the runner (Gradle daemon + GradleWorkerMain test workers, identified
# by `jps -lv`), writes the dumps to the dump dir, and only then kills
# the command (TERM, then KILL after a grace period). The step then
# fails with the command's exit status (143 when killed by the
# watchdog), and a following upload-artifact step with `if: always()`
# preserves the dumps.
#
# The dump distinguishes the two live hang candidates: threads blocked
# in java.net / ByteStreams.copy inside MavenArtifactFetcher =
# the android-all download stall (candidate (a)); threads stuck in
# Robolectric sandbox/classloading init = candidate (c); no test
# worker at all (only the daemon, idle) = a Gradle-level hang, which
# the probe step isolates separately.
#
# Implementation note: the watchdog is a foreground poll loop (no
# background subshell), so no `sleep` child can outlive the script.
# The command itself runs in its OWN session/process group via
# `setsid --wait`, and on timeout the watchdog signals the WHOLE
# group (TERM, then KILL after a grace period) — killing only the
# direct child PID would leave the command's children alive as
# orphans (QA fix-5 break attempt: `bash -c 'sleep 121 & sleep 121'`
# exited 143 but both sleeps survived with PPID 1). In CI the direct
# child is the Gradle client and the test-worker JVMs are its
# children, so the group kill is what actually stops the workers.
# `setsid --wait` propagates the command's exit status (0, 3, 143,
# 137, ...) to `wait`, so status passthrough is unchanged.
#
# Process-group resolution (see `command_pgid` below): `setsid`
# execs the command directly when it is not a process-group leader
# (the normal non-interactive CI case — then the command's pgid is
# its own pid), but forks and waits when it IS one — then the
# command is setsid's child and the child's PGID is the group to
# kill, NOT the child's pid. The helper reads the pgid from `ps`
# rather than assuming either shape.
#
# USAGE: test-watchdog.sh <dump-dir> <timeout-seconds> -- <command...>
#   dump-dir is created if missing. WATCHDOG_KILL_GRACE_SEC (default 15)
#   is the wait between TERM and KILL.
# Exit status is the command's own status (143 if the watchdog killed it).
set -u

DUMP_DIR="$1"
TIMEOUT_SEC="$2"
shift 2
[ "${1:-}" = "--" ] && shift
GRACE_SEC="${WATCHDOG_KILL_GRACE_SEC:-15}"
POLL_SEC=5

mkdir -p "$DUMP_DIR"

# Resolve the process-group id of the watched command. Prints the
# pgid, or nothing if it cannot be determined (caller then falls back
# to signalling the direct child PID only). Never prints the
# watchdog's own process group: `setsid` always creates a NEW
# session, so the command's group is distinct from this script's.
command_pgid() {
  local pgid child child_pgid sid
  sid="$(ps -o sid= -p "$CMD_PID" 2>/dev/null | tr -d '[:space:]' || true)"
  if [ -n "$sid" ] && [ "$sid" = "$CMD_PID" ]; then
    # setsid exec'd directly: session leader, pgid is its own pid.
    echo "$CMD_PID"
    return 0
  fi
  # setsid forked (it was a process-group leader) and waits for its
  # child: the child is the session leader. Its PGID is the group to
  # kill — read it from ps, do NOT use the child's pid (the first
  # child of the waiter may be a grandchild, e.g. a backgrounded
  # `sleep`, whose pid is not a pgid at all).
  child="$(ps --ppid "$CMD_PID" -o pid= 2>/dev/null | head -n 1 | tr -d '[:space:]' || true)"
  if [ -n "$child" ]; then
    child_pgid="$(ps -o pgid= -p "$child" 2>/dev/null | tr -d '[:space:]' || true)"
    if [ -n "$child_pgid" ]; then
      echo "$child_pgid"
      return 0
    fi
  fi
  return 1
}

if ! command -v setsid >/dev/null 2>&1; then
  echo "WATCHDOG: setsid not found — cannot run the command in its own process group; failing fast."
  exit 127
fi

setsid --wait -- "$@" &
CMD_PID=$!

ELAPSED=0
while kill -0 "$CMD_PID" 2>/dev/null; do
  if [ "$ELAPSED" -ge "$TIMEOUT_SEC" ]; then
    echo "WATCHDOG: command (pid $CMD_PID) still running after ${TIMEOUT_SEC}s — capturing thread dumps to $DUMP_DIR"
    {
      echo "=== watchdog fired at: $(date -u +"%Y-%m-%dT%H:%M:%SZ") after ${TIMEOUT_SEC}s; command pid $CMD_PID ==="
      echo
      echo "=== jps -lv (pid -> JVM main class; GradleWorkerMain = test worker, GradleDaemon = daemon) ==="
      jps -lv 2>&1 || echo "(jps unavailable)"
      echo
      echo "=== ps (java/gradle processes) ==="
      ps -ef 2>&1 | grep -i -E "java|gradle" | grep -v grep || echo "(no java/gradle processes listed)"
      echo
      for pid in $(jps -q 2>/dev/null || true); do
        echo "=== jstack $pid ==="
        if command -v jstack >/dev/null 2>&1; then
          jstack "$pid" 2>&1 || echo "(jstack failed for pid $pid)"
        elif command -v jcmd >/dev/null 2>&1; then
          jcmd "$pid" Thread.print 2>&1 || echo "(jcmd failed for pid $pid)"
        else
          echo "(neither jstack nor jcmd available)"
        fi
        echo
      done
    } > "$DUMP_DIR/thread-dump.txt" 2>&1
    echo "WATCHDOG: thread dump written to $DUMP_DIR/thread-dump.txt — terminating process group of command pid $CMD_PID"
    # Signal the WHOLE process group, not just the direct child:
    # the command's children (in CI, the Gradle test-worker JVMs)
    # would otherwise survive as orphans. The setsid waiter itself
    # is also signalled directly (it is the process `wait` is
    # watching; in the fork case it sits outside the new group).
    # Guard: never signal this script's own process group.
    PGID="$(command_pgid || true)"
    OWN_PGID="$(ps -o pgid= -p "$$" 2>/dev/null | tr -d '[:space:]' || true)"
    if [ -n "$PGID" ] && [ "$PGID" != "$OWN_PGID" ]; then
      kill -TERM -- "-$PGID" 2>/dev/null || true
    fi
    kill -TERM "$CMD_PID" 2>/dev/null || true
    sleep "$GRACE_SEC"
    if [ -n "$PGID" ] && [ "$PGID" != "$OWN_PGID" ]; then
      kill -KILL -- "-$PGID" 2>/dev/null || true
    fi
    kill -KILL "$CMD_PID" 2>/dev/null || true
    break
  fi
  sleep "$POLL_SEC"
  ELAPSED=$((ELAPSED + POLL_SEC))
done

wait "$CMD_PID"
STATUS=$?
if [ "$STATUS" -eq 143 ] || [ "$STATUS" -eq 137 ]; then
  echo "WATCHDOG: command was terminated after the ${TIMEOUT_SEC}s watchdog (exit $STATUS); see $DUMP_DIR/thread-dump.txt"
fi
exit "$STATUS"
