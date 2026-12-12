package facebook.reservation;

import lombok.Value;

import java.time.LocalDate;

/** When a house is taken, without telling by whom. The end date is the day of departure, so it is free again. */
@Value
public class ReservedDates {

    LocalDate startDate;
    LocalDate endDate;
}
