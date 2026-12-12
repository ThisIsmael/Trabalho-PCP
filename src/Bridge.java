import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

class Bridge {
    static final int CAPACITY = 5;
    static final double FOLLOW_GAP = 1.0;
    static final int MAX_CARS_PER_TURN = 5;
    static final int MAX_TRUCKS_PER_TURN = 1;

    protected final Clock clock;
    private final boolean useTurnLimit;
    protected final ReentrantLock lock;
    protected final Condition changed;
    private final int[] waiting = new int[Direction.values().length];
    private Direction current;
    private int onBridge;
    private boolean truckOnBridge;
    private int carsInTurn;
    private int trucksInTurn;
    private double lastEntry;
    private double busyStart;
    private double busyTotal;

    Bridge(Clock clock, boolean useTurnLimit) {
        this(clock, useTurnLimit, false);
    }

    protected Bridge(Clock clock, boolean useTurnLimit, boolean fairLock) {
        this.clock = clock;
        this.useTurnLimit = useTurnLimit;
        this.lock = new ReentrantLock(fairLock);
        this.changed = lock.newCondition();
    }

    // Chamar DEPOIS de enter(), antes de dormir durante a travessia.
    // Nas partes 1 a 3 o tempo original do veiculo nao muda.
    double crossingTime(Vehicle vehicle, double originalTime) {
        return originalTime;
    }

    void enter(Vehicle vehicle) throws InterruptedException {
        lock.lock();
        waiting[vehicle.direction.ordinal()]++;
        boolean entered = false;
        boolean loggedWait = false;
        try {
            while (!mayEnter(vehicle)) {
                if (!loggedWait) {
                    System.out.printf("[%6.2f s] %s %d (%s) aguardando na fila%n",
                            clock.now(), vehicle.typeName(), vehicle.id, vehicle.direction);
                    loggedWait = true;
                }
                if (!(vehicle instanceof Truck)
                        && onBridge > 0
                        && !truckOnBridge
                        && onBridge < CAPACITY
                        && current == vehicle.direction
                        && !(waiting[vehicle.direction.opposite().ordinal()] > 0 && turnLimitReached())) {
                    long waitNanos = clock.toNanos(FOLLOW_GAP - (clock.now() - lastEntry));
                    if (waitNanos > 0) {
                        changed.awaitNanos(waitNanos);
                    } else {
                        changed.await();
                    }
                } else {
                    changed.await();
                }
            }
            waiting[vehicle.direction.ordinal()]--;
            entered = true;

            double now = clock.now();
            if (onBridge == 0) {
                busyStart = now;
            }
            if (current != vehicle.direction) {
                current = vehicle.direction;
                carsInTurn = 0;
                trucksInTurn = 0;
            }
            onBridge++;
            if (vehicle instanceof Truck) {
                truckOnBridge = true;
                trucksInTurn++;
            } else {
                carsInTurn++;
            }
            lastEntry = now;
            vehicle.enterTime = now;
            System.out.printf("[%6.2f s] %s %d (%s) entrou na ponte%n",
                    now, vehicle.typeName(), vehicle.id, vehicle.direction);
        } finally {
            if (!entered) {
                waiting[vehicle.direction.ordinal()]--;
            }
            lock.unlock();
        }
    }

    void exit(Vehicle vehicle) {
        lock.lock();
        try {
            double now = clock.now();
            vehicle.exitTime = now;
            System.out.printf("[%6.2f s] %s %d (%s) saiu da ponte%n",
                    now, vehicle.typeName(), vehicle.id, vehicle.direction);
            if (vehicle instanceof Truck) {
                truckOnBridge = false;
            }
            if (--onBridge == 0) {
                busyTotal += now - busyStart;
            }
            changed.signalAll();
        } finally {
            lock.unlock();
        }
    }

    double busyTime() {
        lock.lock();
        try {
            return busyTotal;
        } finally {
            lock.unlock();
        }
    }

    private boolean turnLimitReached() {
        if (!useTurnLimit) {
            return false;
        }
        return carsInTurn >= MAX_CARS_PER_TURN || trucksInTurn >= MAX_TRUCKS_PER_TURN;
    }

    private boolean mayEnter(Vehicle vehicle) {
        if (truckOnBridge) {
            return false;
        }
        Direction d = vehicle.direction;
        Direction opp = d.opposite();

        if (onBridge == 0) {
            if (current == null) {
                return true;
            }
            if (current == d) {
                return !(waiting[opp.ordinal()] > 0 && turnLimitReached());
            }
            return waiting[current.ordinal()] == 0 || turnLimitReached();
        }

        if (vehicle instanceof Truck || onBridge >= CAPACITY || current != d) {
            return false;
        }
        if (waiting[opp.ordinal()] > 0 && turnLimitReached()) {
            return false;
        }
        return clock.now() - lastEntry >= FOLLOW_GAP;
    }
}