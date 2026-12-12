package facebook.house;

import lombok.Value;

@Value
public class HouseDtoResponse {

    long id;
    String name;
    Long unitPrice;
    Long area;
    String description;

    static HouseDtoResponse of(House house) {
        return new HouseDtoResponse(house.getId(), house.getName(), house.getUnitPrice(), house.getArea(), house.getDescription());
    }
}
