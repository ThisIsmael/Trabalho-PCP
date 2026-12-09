import java.util.List;
import java.util.DoubleSummaryStatistics;

final class Statistics {
    private Statistics() {
    }

    static void print(List<Vehicle> vehicles, double busyTime) {
        double totalTime = 0;
        for (Vehicle vehicle : vehicles) {
            totalTime = Math.max(totalTime, vehicle.exitTime);
        }

        for (Direction direction : Direction.values()) {
            long cars = vehicles.stream()
                    .filter(v -> v instanceof Car && v.direction == direction)
                    .count();
            long trucks = vehicles.stream()
                    .filter(v -> v instanceof Truck && v.direction == direction)
                    .count();
            System.out.printf("Cruzaram %s: %d carros, %d caminhoes%n", direction, cars, trucks);
        }

        printWaits("Geral", vehicles);
        printWaits("Carros", vehicles.stream().filter(v -> v instanceof Car).toList());
        printWaits("Caminhoes", vehicles.stream().filter(v -> v instanceof Truck).toList());

        System.out.printf("Tempo total: %.2f s%n", totalTime);
        System.out.printf("Utilizacao da ponte: %.2f%% (%.2f s / %.2f s)%n",
                100 * busyTime / totalTime, busyTime, totalTime);
    }

    private static void printWaits(String label, List<Vehicle> vehicles) {
        if (vehicles.isEmpty()) {
            return;
        }
        DoubleSummaryStatistics waits = vehicles.stream()
                .mapToDouble(v -> v.enterTime - v.arriveTime)
                .summaryStatistics();
        System.out.printf("Espera %s -> min: %.2f s | max: %.2f s | media: %.2f s%n",
                label, waits.getMin(), waits.getMax(), waits.getAverage());
    }
}
