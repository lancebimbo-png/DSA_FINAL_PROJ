// Unit.java: a response unit (ambulance, fire truck, ...). Lives in the Dispatcher's
// hash table (by id) and, while free, in its free-unit array.
public class Unit {
    final int id;
    final String type;
    int location; // vertex where the unit currently is
    boolean busy = false;
    int freeIndex = -1; // position in the free-unit array, -1 when busy

    Unit(int id, String type, int location) {
        this.id = id;
        this.type = type;
        this.location = location;
    }
}