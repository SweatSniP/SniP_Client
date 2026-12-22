package dev.snip;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.util.concurrent.TimeUnit;

/**
 * CPU, GPU and VRAM readings for the HUD. CPU comes from Java. GPU load and VRAM can only be read from
 * NVIDIA cards (through the nvidia-smi tool that comes with their driver); other cards show "n/a".
 */
public final class Sys {
    private Sys() {}

    public static volatile int cpuGame = -1, cpuTotal = -1;
    public static volatile int gpuLoad = -1;
    public static volatile long vramUsedMb = -1, vramTotalMb = -1;
    public static volatile String gpuName = "";

    private static Thread thread;

    public static void ensureRunning() {
        if (thread != null && thread.isAlive()) return;
        thread = new Thread(Sys::loop, "snip-sysinfo");
        thread.setDaemon(true);
        thread.start();
    }

    private static void loop() {
        boolean smiOk = true;
        com.sun.management.OperatingSystemMXBean os = null;
        try {
            os = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        } catch (Throwable ignored) {
        }
        while (true) {
            try {
                if (os != null) {
                    double a = os.getProcessCpuLoad(), b = os.getCpuLoad();
                    cpuGame = a < 0 ? -1 : (int) Math.round(a * 100);
                    cpuTotal = b < 0 ? -1 : (int) Math.round(b * 100);
                }
                if (smiOk) smiOk = smi();
                Thread.sleep(smiOk ? 1500 : 4000);
            } catch (InterruptedException e) {
                return;
            } catch (Throwable t) {
                smiOk = false;
            }
        }
    }

    private static boolean smi() {
        try {
            Process p = new ProcessBuilder("nvidia-smi", "--query-gpu=utilization.gpu,memory.used,memory.total,name",
                "--format=csv,noheader,nounits").redirectErrorStream(true).start();
            if (!p.waitFor(3, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line = r.readLine();
                if (line == null) return false;
                String[] f = line.split(",");
                if (f.length < 4) return false;
                gpuLoad = Integer.parseInt(f[0].trim());
                vramUsedMb = Long.parseLong(f[1].trim());
                vramTotalMb = Long.parseLong(f[2].trim());
                gpuName = f[3].trim();
                return true;
            }
        } catch (Throwable t) {
            return false;
        }
    }
}
