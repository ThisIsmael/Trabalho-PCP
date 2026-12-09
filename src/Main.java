import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class Main {
    static final int CARS_PER_DIRECTION = 50;
    static final int TRUCKS_PER_DIRECTION = 10;
    static final double CAR_CROSS_TIME = 5.0;
    static final double TRUCK_CROSS_TIME = 10.0;
    static final long MILLIS_PER_SIM_SECOND = 100;
    static final long SEED = 42;

    public static void main(String[] args) throws InterruptedException {
        Random random = new Random(SEED);
        Clock clock = new Clock(MILLIS_PER_SIM_SECOND);
        Bridge bridge = new Bridge(clock);
        System.out.printf("Simulacao iniciada: %d carros e %d caminhoes%n",
                2 * CARS_PER_DIRECTION, 2 * TRUCKS_PER_DIRECTION);

        List<Vehicle> vehicles = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            double carArrival = 0;
            for (int i = 0; i < CARS_PER_DIRECTION; i++) {
                carArrival += 1 + random.nextDouble() * 2;
                vehicles.add(new Car(vehicles.size() + 1, direction, carArrival, CAR_CROSS_TIME, bridge, clock));
            }
            double truckArrival = 0;
            for (int i = 0; i < TRUCKS_PER_DIRECTION; i++) {
                truckArrival += 5 + random.nextDouble() * 10;
                vehicles.add(new Truck(vehicles.size() + 1, direction, truckArrival, TRUCK_CROSS_TIME, bridge, clock));
            }
        }

        List<Thread> threads = new ArrayList<>();
        for (Vehicle vehicle : vehicles) {
            Thread thread = new Thread((Runnable) vehicle);
            threads.add(thread);
            thread.start();
        }
        for (Thread thread : threads) {
            thread.join();
        }

        Statistics.print(vehicles, bridge.busyTime());
    }
}
