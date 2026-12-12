package facebook.transfer;

import lombok.Value;

@Value
public class TransferResult {
    TransferDtoResponse transfer;
    /** True when the key was already used and nothing new was done. */
    boolean replayed;
}
