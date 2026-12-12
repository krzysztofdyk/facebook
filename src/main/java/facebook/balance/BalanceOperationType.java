package facebook.balance;

public enum BalanceOperationType {
    /** Opening balance from before new accounts started at zero. Kept for old rows. */
    OPENING,
    TRANSFER_OUT,
    TRANSFER_IN,
    ADMIN_ADJUSTMENT
}
