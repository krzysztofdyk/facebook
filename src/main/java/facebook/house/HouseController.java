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
    public HttpStatus createHouse(@RequestBody HouseDto houseDto){
        houseService.createHouse(houseDto);
        return HttpStatus.CREATED;
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<House> getAllHouses(){
        return houseService.findAllHouses();
    }

    @PutMapping("/{houseId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.OK)
    public HttpStatus updateHouse(@PathVariable Long houseId, @RequestBody HouseDto houseDto) {
        houseService.updateHouse(houseId, houseDto);
        return HttpStatus.OK;
    }

    @DeleteMapping("/{houseId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public HttpStatus deleteHouse(@PathVariable Long houseId) {
        houseService.deleteHouse(houseId);
        return HttpStatus.NO_CONTENT;
    }
}
