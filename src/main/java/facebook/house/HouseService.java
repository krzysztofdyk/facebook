package facebook.house;

import facebook.exeptions.FieldErrors;
import facebook.reservation.ReservationRepository;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@AllArgsConstructor
@Service
@Slf4j
public class HouseService {

    private final HouseRepository houseRepository;
    private final ReservationRepository reservationRepository;

    public House createHouse(HouseDto houseDto){
        validate(houseDto);
        House house = mapDtoToEntity(houseDto);
        houseRepository.save(house);
        log.info("House: {} was created.",houseDto.getName());
        return house;
    }

    private House mapDtoToEntity(HouseDto houseDto) {
        return  House.builder()
                .name(houseDto.getName())
                .unitPrice(toLong(houseDto.getUnitPrice()))
                .area(toLong(houseDto.getArea()))
                .description(houseDto.getDescription())
                .build();
    }

    public List<House> findAllHouses() {
        log.info("All houses were provided.");
        return houseRepository.findAll();

    }

    public List<HouseDto> mapEntityToDtoList(List<House> houseList){
        return houseList.stream()
                .map(this::mapEntityToDto)
                .collect(Collectors.toList());
    }

    private HouseDto mapEntityToDto(House house) {
        return HouseDto.builder()
                .name(house.getName())
                .unitPrice(toDecimal(house.getUnitPrice()))
                .area(toDecimal(house.getArea()))
                .description(house.getDescription())
                .build();
    }

    public void deleteHouse(Long houseId) {
        House house = findHouse(houseId);
        if (reservationRepository.existsByHouse_Id(houseId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The house has reservations, so it cannot be deleted.");
        }
        houseRepository.delete(house);
        log.info("House: " + house.getName() + " was deleted.");
    }

    public House updateHouse(Long houseId, HouseDto houseDto) {
        House house = findHouse(houseId);
        validate(houseDto);
        house.setName(houseDto.getName());
        house.setUnitPrice(toLong(houseDto.getUnitPrice()));
        house.setArea(toLong(houseDto.getArea()));
        house.setDescription(houseDto.getDescription());
        houseRepository.save(house);
        log.info("House: {} was updated.", house.getName());
        return house;
    }

    private static void validate(HouseDto houseDto) {
        FieldErrors errors = new FieldErrors();
        errors.checkRequiredText("name", "Name", houseDto.getName());
        if (houseDto.getUnitPrice() == null) {
            errors.add("unitPrice", "Price is required.");
        }
        checkWholeNumber(errors, "unitPrice", "Price", houseDto.getUnitPrice());
        checkWholeNumber(errors, "area", "Area", houseDto.getArea());
        errors.checkText("description", "Description", houseDto.getDescription());
        errors.throwIfAny();
    }

    private static void checkWholeNumber(FieldErrors errors, String field, String label, BigDecimal value) {
        try {
            if (value == null || value.longValueExact() >= 0) {
                return;
            }
        } catch (ArithmeticException fractionOrTooLarge) {
            // The same answer as for a negative number.
        }
        errors.add(field, label + " must be a whole number, zero or more.");
    }

    private static Long toLong(BigDecimal value) {
        return value == null ? null : value.longValueExact();
    }

    private static BigDecimal toDecimal(Long value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

    private House findHouse(Long houseId) {
        return houseRepository.findById(houseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "House was not found."));
    }
}
