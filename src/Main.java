import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Scanner;

public class Main {
    static final int CARS_PER_DIRECTION = 50;
    static final int TRUCKS_PER_DIRECTION = 10;
    static final int PART4_CARS_PER_DIRECTION = 60;   // n = 120 no total
    static final int PART4_TRUCKS_PER_DIRECTION = 5;  // m = 10 no total
    static final double CAR_CROSS_TIME = 5.0;
    static final double TRUCK_CROSS_TIME = 10.0;
    static final long MILLIS_PER_SIM_SECOND = 100;
    static final long SEED = 42;

    public static void main(String[] args) throws InterruptedException {
        int part = readPart(args);
        boolean useTurnLimit = (part >= 2);
        int carsPerDirection = part == 4 ? PART4_CARS_PER_DIRECTION : CARS_PER_DIRECTION;
        int trucksPerDirection = part == 4 ? PART4_TRUCKS_PER_DIRECTION
                : (part == 3 ? TRUCKS_PER_DIRECTION : 0);

        Random random = new Random(SEED);
        Clock clock = new Clock(MILLIS_PER_SIM_SECOND);
        Bridge bridge = part == 4
                ? new DualBridge(clock)
                : new Bridge(clock, useTurnLimit);
        System.out.printf("Simulacao Parte %d iniciada: %d carros e %d caminhoes%n",
                part, 2 * carsPerDirection, 2 * trucksPerDirection);

        List<Vehicle> vehicles = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            double carArrival = 0;
            for (int i = 0; i < carsPerDirection; i++) {
                carArrival += 1 + random.nextDouble() * 2;
                vehicles.add(new Car(vehicles.size() + 1, direction, carArrival, CAR_CROSS_TIME, bridge, clock));
            }
            double truckArrival = 0;
            for (int i = 0; i < trucksPerDirection; i++) {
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
        if (bridge instanceof DualBridge) {
            ((DualBridge) bridge).printStatistics();
        }
    }

    private static int readPart(String[] args) {
        int part;
        if (args.length > 0) {
            part = Integer.parseInt(args[0]);
        } else {
            Scanner scanner = new Scanner(System.in);
            System.out.print("Escolha a parte para simular (1, 2, 3 ou 4): ");
            part = scanner.nextInt();
        }
        if (part < 1 || part > 4) {
            throw new IllegalArgumentException("Parte invalida: " + part);
        }
        return part;
    }
}