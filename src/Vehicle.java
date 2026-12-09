abstract class Vehicle {
    final int id;
    final Direction direction;
    final double arriveTime;
    final double crossTime;
    double enterTime;
    double exitTime;

    Vehicle(int id, Direction direction, double arriveTime, double crossTime) {
        this.id = id;
        this.direction = direction;
        this.arriveTime = arriveTime;
        this.crossTime = crossTime;
    }

    abstract String typeName();
}