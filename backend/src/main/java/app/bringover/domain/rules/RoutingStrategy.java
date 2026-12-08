package app.bringover.domain.rules;

public enum RoutingStrategy {
    ROUND_ROBIN,
    WEIGHTED,
    TERRITORY,
    MANUAL_QUEUE
}
