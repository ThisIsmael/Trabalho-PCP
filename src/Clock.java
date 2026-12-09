import java.util.concurrent.TimeUnit;

final class Clock {
    private final long startNanos = System.nanoTime();
    private final long nanosPerSimSecond;

    Clock(long millisPerSimSecond) {
        this.nanosPerSimSecond = millisPerSimSecond * 1_000_000L;
    }

    double now() {
        return (double) (System.nanoTime() - startNanos) / nanosPerSimSecond;
    }

    long toNanos(double simSeconds) {
        return (long) (simSeconds * nanosPerSimSecond);
    }

    void sleep(double simSeconds) throws InterruptedException {
        TimeUnit.NANOSECONDS.sleep(toNanos(simSeconds));
    }

    void sleepUntil(double simTime) throws InterruptedException {
        sleep(simTime - now());
    }
}
