import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;

// Coordenador exclusivo da parte 4. Ambas as pontes e as filas sao
// protegidas pelo MESMO lock: decidir a rota e reservar a vaga e atomico.
final class DualBridge extends Bridge {
    private static final int OLD_CAPACITY = 2;
    private static final double OLD_GAP = 2.0;
    private static final double OLD_CROSS_TIME = 4.0;
    private static final double MAIN_CAR_TIME = 5.0;
    private static final double MAIN_TRUCK_TIME = 10.0;

    private final Map<Direction, ArrayDeque<Ticket>> queues = new EnumMap<>(Direction.class);
    private final Map<Vehicle, Lane> active = new IdentityHashMap<>();
    private final Lane main = new Lane("principal", Bridge.CAPACITY, Bridge.FOLLOW_GAP, true);
    private final Lane old = new Lane("antiga", OLD_CAPACITY, OLD_GAP, false);
    private long sequence;
    private double unionStart;
    private double unionBusy;
    private double lastExit;

    private static final class Ticket {
        final Vehicle vehicle;
        final long order;
        Ticket(Vehicle vehicle, long order) {
            this.vehicle = vehicle;
            this.order = order;
        }
    }

    private static final class Lane {
        final String name;
        final int capacity;
        final double gap;
        final boolean allowsTrucks;
        Direction current;
        int count;
        boolean truck;
        int carsInTurn;
        int trucksInTurn;
        double lastEntry;
        double busyStart;
        double busyTotal;
        int carsPassed;
        int trucksPassed;

        Lane(String name, int capacity, double gap, boolean allowsTrucks) {
            this.name = name;
            this.capacity = capacity;
            this.gap = gap;
            this.allowsTrucks = allowsTrucks;
        }

        boolean limitReached() {
            return carsInTurn >= Bridge.MAX_CARS_PER_TURN
                    || trucksInTurn >= Bridge.MAX_TRUCKS_PER_TURN;
        }
    }

    private static final class Choice {
        final Ticket ticket;
        final Lane lane;
        Choice(Ticket ticket, Lane lane) {
            this.ticket = ticket;
            this.lane = lane;
        }
    }

    DualBridge(Clock clock) {
        super(clock, true, true);
        for (Direction d : Direction.values()) queues.put(d, new ArrayDeque<>());
    }

    @Override
    void enter(Vehicle vehicle) throws InterruptedException {
        lock.lockInterruptibly();
        ArrayDeque<Ticket> queue = queues.get(vehicle.direction);
        Ticket ticket = new Ticket(vehicle, sequence++);
        boolean entered = false;
        boolean loggedWait = false;
        try {
            queue.addLast(ticket);
            changed.signalAll();
            while (true) {
                double now = clock.now();
                Choice choice = choose(now);
                if (choice != null && choice.ticket == ticket) {
                    queue.removeFirst();
                    reserve(vehicle, choice.lane, now);
                    entered = true;
                    changed.signalAll();
                    return;
                }
                if (!loggedWait) {
                    System.out.printf("[%6.2f s] %s %d (%s) aguardando na fila%n",
                            now, vehicle.typeName(), vehicle.id, vehicle.direction);
                    loggedWait = true;
                }
                // Acordar tambem quando Ts/Ts' vencer, mesmo sem uma saida.
                double delay = nextGap(now);
                if (choice == null && Double.isFinite(delay)) {
                    changed.awaitNanos(Math.max(1L, clock.toNanos(delay)));
                } else {
                    changed.await();
                }
            }
        } finally {
            if (!entered) {
                queue.remove(ticket);
                changed.signalAll();
            }
            lock.unlock();
        }
    }

    private boolean hasEligibleHead(Direction direction, Lane lane) {
        Ticket head = queues.get(direction).peekFirst();
        return head != null && (lane.allowsTrucks || !(head.vehicle instanceof Truck));
    }

    private boolean mayEnter(Ticket ticket, Lane lane, double now) {
        Vehicle v = ticket.vehicle;
        Direction d = v.direction;
        boolean truck = v instanceof Truck;
        if ((truck && !lane.allowsTrucks) || lane.truck) return false;
        boolean oppositeWaiting = hasEligibleHead(d.opposite(), lane);
        if (lane.count == 0) {
            if (lane.current == null) return true;
            if (lane.current == d) return !(oppositeWaiting && lane.limitReached());
            return !hasEligibleHead(lane.current, lane) || lane.limitReached();
        }
        if (truck || lane.count >= lane.capacity || lane.current != d) return false;
        if (oppositeWaiting && lane.limitReached()) return false;
        return now - lane.lastEntry >= lane.gap;
    }

    // Escalonamento local: tenta colocar um veiculo em cada ponte,
    // sem ultrapassar a cabeca de nenhuma fila. Se isso nao for possivel,
    // usa a cabeca mais antiga que pode entrar em alguma ponte.
    private Choice choose(double now) {
        Ticket bestMain = null;
        Ticket bestAny = null;
        boolean bestAnyMain = false;
        boolean bestAnyOld = false;
        for (Direction d : Direction.values()) {
            Ticket t = queues.get(d).peekFirst();
            if (t == null) continue;
            boolean canMain = mayEnter(t, main, now);
            boolean canOld = mayEnter(t, old, now);
            if (!canMain && !canOld) continue;
            if (bestAny == null || t.order < bestAny.order) {
                bestAny = t;
                bestAnyMain = canMain;
                bestAnyOld = canOld;
            }
            // Se ambas as pontes puderem receber cabecas diferentes,
            // reserve primeiro a principal; a proxima escolha sera refeita.
            if (canMain) {
                Ticket other = queues.get(d.opposite()).peekFirst();
                if (other != null && mayEnter(other, old, now)) {
                    if (bestMain == null || t.order < bestMain.order) bestMain = t;
                }
            }
        }
        if (bestMain != null) return new Choice(bestMain, main);
        if (bestAny == null) return null;
        if (bestAnyOld && (!bestAnyMain || main.count > 0)) {
            return new Choice(bestAny, old);
        }
        return new Choice(bestAny, main);
    }

    private double nextGap(double now) {
        double next = Double.POSITIVE_INFINITY;
        for (Lane lane : new Lane[]{main, old}) {
            if (lane.count > 0 && !lane.truck && lane.count < lane.capacity) {
                double remaining = lane.gap - (now - lane.lastEntry);
                if (remaining > 0) next = Math.min(next, remaining);
            }
        }
        return next;
    }

    private void reserve(Vehicle vehicle, Lane lane, double now) {
        if (active.isEmpty()) unionStart = now;
        if (lane.count == 0) lane.busyStart = now;
        if (lane.current != vehicle.direction) {
            lane.current = vehicle.direction;
            lane.carsInTurn = 0;
            lane.trucksInTurn = 0;
        }
        lane.count++;
        if (vehicle instanceof Truck) {
            lane.truck = true;
            lane.trucksInTurn++;
        } else {
            lane.carsInTurn++;
        }
        lane.lastEntry = now;
        active.put(vehicle, lane);
        vehicle.enterTime = now;
        System.out.printf("[%6.2f s] %s %d (%s) entrou na ponte %s%n",
                now, vehicle.typeName(), vehicle.id, vehicle.direction, lane.name);
    }

    @Override
    double crossingTime(Vehicle vehicle, double originalTime) {
        lock.lock();
        try {
            Lane lane = active.get(vehicle);
            if (lane == null) throw new IllegalStateException("Veiculo ainda nao entrou na ponte");
            if (lane == old) return OLD_CROSS_TIME;
            return vehicle instanceof Truck ? MAIN_TRUCK_TIME : MAIN_CAR_TIME;
        } finally {
            lock.unlock();
        }
    }

    @Override
    void exit(Vehicle vehicle) {
        lock.lock();
        try {
            Lane lane = active.remove(vehicle);
            if (lane == null) throw new IllegalStateException("Veiculo fora das pontes");
            double now = clock.now();
            vehicle.exitTime = now;
            if (vehicle instanceof Truck) {
                lane.truck = false;
                lane.trucksPassed++;
            } else {
                lane.carsPassed++;
            }
            if (--lane.count == 0) lane.busyTotal += now - lane.busyStart;
            if (active.isEmpty()) unionBusy += now - unionStart;
            lastExit = now;
            System.out.printf("[%6.2f s] %s %d (%s) saiu da ponte %s%n",
                    now, vehicle.typeName(), vehicle.id, vehicle.direction, lane.name);
            changed.signalAll();
        } finally {
            lock.unlock();
        }
    }

    @Override
    double busyTime() {
        lock.lock();
        try {
            return unionBusy + (active.isEmpty() ? 0 : clock.now() - unionStart);
        } finally {
            lock.unlock();
        }
    }

    void printStatistics() {
        lock.lock();
        try {
            System.out.println("\n--- Estatisticas das duas pontes ---");
            for (Lane lane : new Lane[]{main, old}) {
                System.out.printf("Ponte %s: %d carros, %d caminhoes, ocupacao %.2f s%n",
                        lane.name, lane.carsPassed, lane.trucksPassed, lane.busyTotal);
            }
            System.out.printf("Tempo com pelo menos uma ponte ocupada: %.2f s%n", busyTime());
            System.out.printf("Tempo ate a ultima saida: %.2f s%n", lastExit);
        } finally {
            lock.unlock();
        }
    }
}