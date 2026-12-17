package com.pawcare.service;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.RescheduleStayRequest;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.RescheduleHistory;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleHistoryRepository;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StayService {
  public static final int MAX_CAPACITY_PER_TYPE = 4;

  private final StayRepository stayRepository;
  private final RescheduleHistoryRepository rescheduleHistoryRepository;
  private final String configuredToday;

  public StayService(
      StayRepository stayRepository,
      RescheduleHistoryRepository rescheduleHistoryRepository,
      @Value("${pawcare.today:2026-12-20}") String configuredToday) {
    this.stayRepository = stayRepository;
    this.rescheduleHistoryRepository = rescheduleHistoryRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  public List<Stay> listStays(String statusFilter, String nameFilter) {
    List<Stay> stays = stayRepository.findAllByOrderByIdAsc();
    if (statusFilter != null && !statusFilter.isEmpty()) {
      StayStatus targetStatus;
      try {
        targetStatus = StayStatus.valueOf(statusFilter.trim());
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status");
      }
      stays = stays.stream().filter(stay -> stay.getStatus() == targetStatus).toList();
    }
    if (nameFilter != null && !nameFilter.trim().isEmpty()) {
      String trimmedName = nameFilter.trim();
      String normalizedName = trimmedName.toLowerCase(java.util.Locale.ROOT);
      stays = stays.stream()
          .filter(stay -> stay.getPetName()
              .toLowerCase(java.util.Locale.ROOT)
              .contains(normalizedName))
          .toList();
    }
    return stays;
  }

  public Stay cancelStay(Long id) {
    Stay stay = stayRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
    }
    stay.setStatus(StayStatus.CANCELLED);
    return stayRepository.save(stay);
  }

  @Transactional
  public Map<String, Object> rescheduleStay(Long id, RescheduleStayRequest request) {
    Stay stay = stayRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));

    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be rescheduled");
    }

    String rawNewDate = request == null ? null : request.getNewDate();
    LocalDate newDate = parseStrictDate(rawNewDate, "newDate");
    LocalDate oldDate = stay.getCheckInDate();
    LocalDate today = getToday();

    if (newDate.isEqual(oldDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate must be different from the current pickup date");
    }
    if (newDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate cannot be before TODAY");
    }
    if (oldDate.isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot reschedule a stay whose pickup date is in the past");
    }
    if (stay.getRescheduleCount() >= 2) {
      throw new ApiException(HttpStatus.CONFLICT, "Stay has reached the reschedule limit");
    }

    long usedCapacity = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        newDate, stay.getKennelType(), StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(HttpStatus.CONFLICT, "No available kennels for this date");
    }

    int noticeDays = (int) ChronoUnit.DAYS.between(today, oldDate);
    long fee;
    if (noticeDays >= 3) {
      fee = 0;
    } else if (noticeDays >= 1) {
      fee = roundPercentage(stay.getTotalPrice(), 15);
    } else {
      fee = roundPercentage(stay.getTotalPrice(), 30);
    }

    RescheduleHistory history = new RescheduleHistory();
    history.setStayId(stay.getId());
    history.setOldDate(oldDate);
    history.setNewDate(newDate);
    history.setNoticeDays(noticeDays);
    history.setFee(fee);
    history.setCreatedDate(today);

    stay.setCheckInDate(newDate);
    stay.setRescheduleCount(stay.getRescheduleCount() + 1);
    stay.setTotalFee(stay.getTotalFee() + fee);

    Stay updatedStay = stayRepository.save(stay);
    RescheduleHistory savedHistory = rescheduleHistoryRepository.save(history);

    List<RescheduleHistory> histories =
        rescheduleHistoryRepository.findByStayIdOrderByIdAsc(stay.getId());
    return Map.of(
        "stay", updatedStay,
        "fee", fee,
        "history", histories);
  }

  public List<RescheduleHistory> getRescheduleHistory(Long id) {
    if (!stayRepository.existsById(id)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Stay not found");
    }
    return rescheduleHistoryRepository.findByStayIdOrderByIdAsc(id);
  }

  @Transactional
  public Stay completeStay(Long id, CompleteStayRequest request) {
    Stay stay = stayRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be completed");
    }

    LocalDate today = getToday();
    if (stay.getCheckInDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot complete a stay before its pickup date");
    }

    String loyaltyCode = request == null || request.getLoyaltyCode() == null
        ? ""
        : request.getLoyaltyCode().trim();
    long discount = 0;
    if (!loyaltyCode.isEmpty()) {
      if (!"PAW10".equals(loyaltyCode)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid loyaltyCode");
      }
      if (stay.getNights() < 2) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "PAW10 requires a stay of at least 2 nights");
      }
      discount = Math.min(roundPercentage(stay.getTotalPrice(), 10), 100_000);
    }

    stay.setDiscount(discount);
    stay.setFinalAmount(stay.getTotalPrice() + stay.getTotalFee() - discount);
    stay.setStatus(StayStatus.COMPLETED);
    stay.setCompletedDate(today);
    return stayRepository.save(stay);
  }

  public Map<String, Object> getDailyReport(String rawDate) {
    LocalDate date = parseStrictDate(rawDate, "date");
    Map<String, Object> capacity = new HashMap<>();
    for (KennelType kennelType : KennelType.values()) {
      long booked = stayRepository.findByCheckInDateAndKennelTypeAndStatus(
          date, kennelType, StayStatus.BOOKED).size();
      capacity.put(kennelType.name(), Map.of(
          "booked", booked,
          "remaining", MAX_CAPACITY_PER_TYPE - booked));
    }

    List<Stay> completedStays = stayRepository.findByCompletedDateAndStatus(
        date, StayStatus.COMPLETED);
    long totalPrice = 0;
    long totalFee = 0;
    long discount = 0;
    long finalAmount = 0;
    for (Stay stay : completedStays) {
      totalPrice += stay.getTotalPrice();
      totalFee += stay.getTotalFee();
      discount += stay.getDiscount();
      finalAmount += stay.getFinalAmount();
    }
    Map<String, Object> revenue = Map.of(
        "count", completedStays.size(),
        "totalPrice", totalPrice,
        "totalFee", totalFee,
        "discount", discount,
        "finalAmount", finalAmount);
    return Map.of("date", date, "capacity", capacity, "revenue", revenue);
  }

  private long roundPercentage(long amount, int percent) {
    return (amount * percent + 50) / 100;
  }

  public Stay createStay(CreateStayRequest request) {
    if (request == null || request.getPetName() == null || request.getPetName().isBlank()
        || request.getOwnerName() == null || request.getOwnerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "petName and ownerName are required");
    }
    KennelType kennelType;
    try {
      kennelType = KennelType.valueOf(request.getKennelType());
    } catch (Exception ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType must be SMALL or LARGE");
    }
    LocalDate checkInDate = parseStrictDate(request.getCheckInDate(), "checkInDate");
    if (checkInDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot book a date in the past");
    }
    if (request.getNights() == null || request.getNights() < 1 || request.getNights() > 30) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "nights must be between 1 and 30");
    }
    long usedCapacity = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        checkInDate, kennelType, StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(HttpStatus.CONFLICT, "No available kennels for this date");
    }

    Stay stay = new Stay();
    stay.setPetName(request.getPetName().trim());
    stay.setOwnerName(request.getOwnerName().trim());
    stay.setKennelType(kennelType);
    stay.setCheckInDate(checkInDate);
    stay.setNights(request.getNights());
    stay.setTotalPrice(kennelType.getPricePerNight() * request.getNights());
    stay.setStatus(StayStatus.BOOKED);
    return stayRepository.save(stay);
  }
}
