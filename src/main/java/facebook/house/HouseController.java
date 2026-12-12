package facebook.house;

import facebook.reservation.ReservedDates;
import facebook.openapi.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@AllArgsConstructor
@RequestMapping("/api/houses")
@Tag(name = "Houses")
public class HouseController {

    private final HouseService houseService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a house")
    @ErrorResponse(code = 400, message = "Price must be a whole number, zero or more.", field = "unitPrice")
    @ErrorResponse(code = 400, message = "Name is required.", field = "name")
    public HouseDtoResponse createHouse(@RequestBody HouseDto houseDto){
        return houseService.createHouse(houseDto);
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "List houses")
    public List<HouseDtoResponse> getAllHouses(){
        return houseService.findAllHouses();
    }

    @GetMapping("/{houseId}")
    @Operation(summary = "Get a house")
    @ErrorResponse(code = 404, message = "House was not found.")
    public HouseDtoResponse getHouse(@PathVariable Long houseId) {
        return houseService.getHouse(houseId);
    }

    /** Current and future stays, for a calendar. */
    @GetMapping("/{houseId}/reserved-dates")
    @Operation(summary = "Dates when a house is taken", description = "Current and future stays, without the guests. The house is free again on endDate.")
    @ErrorResponse(code = 404, message = "House was not found.")
    public List<ReservedDates> getReservedDates(@PathVariable Long houseId) {
        return houseService.findReservedDates(houseId);
    }

    @PutMapping("/{houseId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Edit a house", description = "Replaces all fields: a missing area or description is cleared.")
    @ErrorResponse(code = 400, message = "Price must be a whole number, zero or more.", field = "unitPrice")
    @ErrorResponse(code = 404, message = "House was not found.")
    public HouseDtoResponse updateHouse(@PathVariable Long houseId, @RequestBody HouseDto houseDto) {
        return houseService.updateHouse(houseId, houseDto);
    }

    @DeleteMapping("/{houseId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a house")
    @ErrorResponse(code = 404, message = "House was not found.")
    @ErrorResponse(code = 409, message = "The house has reservations, so it cannot be deleted.")
    public void deleteHouse(@PathVariable Long houseId) {
        houseService.deleteHouse(houseId);
    }
}
