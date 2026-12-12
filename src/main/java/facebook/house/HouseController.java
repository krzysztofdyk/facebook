package facebook.house;

import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@AllArgsConstructor
@RequestMapping("/api/houses")
public class HouseController {

    private final HouseService houseService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public House createHouse(@RequestBody HouseDto houseDto){
        return houseService.createHouse(houseDto);
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<House> getAllHouses(){
        return houseService.findAllHouses();
    }

    @PutMapping("/{houseId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.OK)
    public House updateHouse(@PathVariable Long houseId, @RequestBody HouseDto houseDto) {
        return houseService.updateHouse(houseId, houseDto);
    }

    @DeleteMapping("/{houseId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteHouse(@PathVariable Long houseId) {
        houseService.deleteHouse(houseId);
    }
}
