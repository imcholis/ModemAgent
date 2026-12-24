#!/system/bin/sh
# Modem Agent — Magisk service.d boot launcher.
# No logic here: it only asks Android to start the agent's foreground service.
# Install:
#   adb push scripts/01-modem-agent.sh /data/local/tmp/
#   adb shell su -c "cp /data/local/tmp/01-modem-agent.sh /data/adb/service.d/ && chmod 755 /data/adb/service.d/01-modem-agent.sh"
PKG=com.modemagent
am start-foreground-service -n $PKG/.core.AgentService 2>/dev/null || am startservice -n $PKG/.core.AgentService 2>/dev/null
