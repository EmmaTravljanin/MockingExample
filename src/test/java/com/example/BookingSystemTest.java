package com.example;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("BookingSystem - Enhetstester")
class BookingSystemTest {

    @Mock
    private TimeProvider timeProvider;

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private BookingSystem bookingSystem;

    private static final String ROOM_ID = "room-123";
    private static final String ROOM_NAME = "Konferensrum A";

    private LocalDateTime now;
    private LocalDateTime futureStart;
    private LocalDateTime futureEnd;
    private Room availableRoom;
    private Room unavailableRoom;

    @BeforeEach
    void setUp() {
        now = LocalDateTime.of(2026, 6, 29, 10, 0);
        futureStart = now.plusHours(2);
        futureEnd = now.plusHours(4);

        availableRoom = new Room(ROOM_ID, ROOM_NAME);

        unavailableRoom = new Room("room-456", "Konferensrum B");
        Booking existingBooking = new Booking("existing-123", "room-456", futureStart, futureEnd);
        unavailableRoom.addBooking(existingBooking);

        lenient().when(timeProvider.getCurrentTime()).thenReturn(now);
    }

    // ==================== TESTS FÖR bookRoom ====================

    @Test
    @DisplayName("bookRoom - ska lyckas boka rum när alla villkor är uppfyllda")
    void bookRoom_ShouldSucceed_WhenAllConditionsMet() throws NotificationException {
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doNothing().when(notificationService).sendBookingConfirmation(any(Booking.class));

        boolean result = bookingSystem.bookRoom(ROOM_ID, futureStart, futureEnd);

        assertThat(result).isTrue();
        verify(roomRepository).findById(ROOM_ID);
        verify(roomRepository).save(availableRoom);
        verify(notificationService).sendBookingConfirmation(any(Booking.class));
    }

    @Test
    @DisplayName("bookRoom - ska returnera false när rummet inte är tillgängligt")
    void bookRoom_ShouldReturnFalse_WhenRoomNotAvailable() throws NotificationException {
        when(roomRepository.findById("room-456")).thenReturn(Optional.of(unavailableRoom));

        boolean result = bookingSystem.bookRoom("room-456", futureStart, futureEnd);

        assertThat(result).isFalse();
        verify(roomRepository).findById("room-456");
        verify(roomRepository, never()).save(any(Room.class));
        verify(notificationService, never()).sendBookingConfirmation(any(Booking.class));
    }

    @Test
    @DisplayName("bookRoom - ska kasta IllegalArgumentException när rummet inte existerar")
    void bookRoom_ShouldThrowException_WhenRoomNotFound() throws NotificationException {
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingSystem.bookRoom(ROOM_ID, futureStart, futureEnd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Rummet existerar inte");

        verify(roomRepository).findById(ROOM_ID);
        verify(roomRepository, never()).save(any(Room.class));
        verify(notificationService, never()).sendBookingConfirmation(any(Booking.class));
    }

    @Test
    @DisplayName("bookRoom - ska kasta IllegalArgumentException när starttid är i dåtid")
    void bookRoom_ShouldThrowException_WhenStartTimeInPast() throws NotificationException {
        LocalDateTime pastTime = now.minusHours(1);

        assertThatThrownBy(() -> bookingSystem.bookRoom(ROOM_ID, pastTime, futureEnd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Kan inte boka tid i dåtid");

        verifyNoInteractions(roomRepository);
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("bookRoom - ska kasta IllegalArgumentException när sluttid är före starttid")
    void bookRoom_ShouldThrowException_WhenEndTimeBeforeStartTime() throws NotificationException {
        LocalDateTime invalidEnd = futureStart.minusHours(1);

        assertThatThrownBy(() -> bookingSystem.bookRoom(ROOM_ID, futureStart, invalidEnd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Sluttid måste vara efter starttid");

        verifyNoInteractions(roomRepository);
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("bookRoom - ska inte kasta för lika tider")
    void bookRoom_ShouldNotThrowForEqualTimes() throws NotificationException {
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doNothing().when(notificationService).sendBookingConfirmation(any(Booking.class));

        boolean result = bookingSystem.bookRoom(ROOM_ID, futureStart, futureStart);

        assertThat(result).isTrue();
        verify(roomRepository).findById(ROOM_ID);
        verify(roomRepository).save(any(Room.class));
        verify(notificationService).sendBookingConfirmation(any(Booking.class));
    }

    @Test
    @DisplayName("bookRoom - ska fortsätta även om notifieringen misslyckas")
    void bookRoom_ShouldContinue_WhenNotificationFails() throws NotificationException {
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doThrow(new NotificationException("Email service unavailable")).when(notificationService)
                .sendBookingConfirmation(any(Booking.class));

        boolean result = bookingSystem.bookRoom(ROOM_ID, futureStart, futureEnd);

        assertThat(result).isTrue();
        verify(notificationService).sendBookingConfirmation(any(Booking.class));
        verify(roomRepository).save(availableRoom);
    }

    @Test
    @DisplayName("bookRoom - ska lägga till bokning i rummet och spara")
    void bookRoom_ShouldAddBookingToRoomAndSave() throws NotificationException {
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doNothing().when(notificationService).sendBookingConfirmation(any(Booking.class));

        bookingSystem.bookRoom(ROOM_ID, futureStart, futureEnd);

        verify(roomRepository).save(any(Room.class));
    }

    @Test
    @DisplayName("bookRoom - ska kasta IllegalArgumentException när roomId är null")
    void bookRoom_ShouldThrowException_WhenRoomIdIsNull() throws NotificationException {
        assertThatThrownBy(() -> bookingSystem.bookRoom(null, futureStart, futureEnd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Bokning kräver giltiga start- och sluttider samt rum-id");

        verifyNoInteractions(roomRepository);
    }

    @Test
    @DisplayName("bookRoom - ska kasta IllegalArgumentException när roomId är tom sträng")
    void bookRoom_ShouldThrowException_WhenRoomIdIsEmpty() throws NotificationException {
        when(roomRepository.findById("")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingSystem.bookRoom("", futureStart, futureEnd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Rummet existerar inte");

        verify(roomRepository).findById("");
    }

    @ParameterizedTest
    @MethodSource("provideInvalidTimeParameters")
    @DisplayName("bookRoom - ska kasta IllegalArgumentException för ogiltiga tidsparametrar (null)")
    void bookRoom_ShouldThrowException_WhenTimeParametersInvalid(LocalDateTime startTime,
                                                                 LocalDateTime endTime) throws NotificationException {
        assertThatThrownBy(() -> bookingSystem.bookRoom(ROOM_ID, startTime, endTime))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Bokning kräver giltiga start- och sluttider samt rum-id");

        verifyNoInteractions(roomRepository);
    }

    private static Stream<Arguments> provideInvalidTimeParameters() {
        LocalDateTime now = LocalDateTime.now();
        return Stream.of(
                Arguments.of(null, now.plusHours(2)),
                Arguments.of(now.plusHours(2), null),
                Arguments.of(null, null)
        );
    }

    // ==================== TESTS FÖR getAvailableRooms ====================

    @Test
    @DisplayName("getAvailableRooms - ska returnera lista över tillgängliga rum")
    void getAvailableRooms_ShouldReturnListOfAvailableRooms() {
        List<Room> allRooms = Arrays.asList(availableRoom, unavailableRoom);
        when(roomRepository.findAll()).thenReturn(allRooms);

        List<Room> result = bookingSystem.getAvailableRooms(futureStart, futureEnd);

        assertThat(result)
                .isNotNull()
                .hasSize(1)
                .containsExactly(availableRoom)
                .doesNotContain(unavailableRoom);

        verify(roomRepository).findAll();
    }

    @Test
    @DisplayName("getAvailableRooms - ska returnera tom lista när inga rum är tillgängliga")
    void getAvailableRooms_ShouldReturnEmptyList_WhenNoRoomsAvailable() {
        when(roomRepository.findAll()).thenReturn(Collections.singletonList(unavailableRoom));

        List<Room> result = bookingSystem.getAvailableRooms(futureStart, futureEnd);

        assertThat(result).isNotNull().isEmpty();
        verify(roomRepository).findAll();
    }

    @Test
    @DisplayName("getAvailableRooms - ska returnera tom lista när inga rum finns")
    void getAvailableRooms_ShouldReturnEmptyList_WhenNoRoomsExist() {
        when(roomRepository.findAll()).thenReturn(Collections.emptyList());

        List<Room> result = bookingSystem.getAvailableRooms(futureStart, futureEnd);

        assertThat(result).isNotNull().isEmpty();
        verify(roomRepository).findAll();
    }

    @Test
    @DisplayName("getAvailableRooms - ska filtrera bort rum som är upptagna delar av tiden")
    void getAvailableRooms_ShouldFilterOutPartiallyOccupiedRooms() {
        LocalDateTime partialStart = futureStart.plusHours(1);
        LocalDateTime partialEnd = futureEnd.minusHours(1);

        Room partiallyOccupiedRoom = new Room("room-789", "Flexrum");
        Booking partialBooking = new Booking("partial-123", "room-789", partialStart, partialEnd);
        partiallyOccupiedRoom.addBooking(partialBooking);

        List<Room> allRooms = Arrays.asList(availableRoom, unavailableRoom, partiallyOccupiedRoom);
        when(roomRepository.findAll()).thenReturn(allRooms);

        List<Room> result = bookingSystem.getAvailableRooms(futureStart, futureEnd);

        assertThat(result)
                .hasSize(1)
                .containsExactly(availableRoom);
    }

    @Test
    @DisplayName("getAvailableRooms - ska kasta IllegalArgumentException när sluttid är före starttid")
    void getAvailableRooms_ShouldThrowException_WhenEndTimeBeforeStartTime() {
        LocalDateTime invalidEnd = futureStart.minusHours(1);

        assertThatThrownBy(() -> bookingSystem.getAvailableRooms(futureStart, invalidEnd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Sluttid måste vara efter starttid");

        verifyNoInteractions(roomRepository);
    }

    @Test
    @DisplayName("getAvailableRooms - ska inte kasta för lika tider")
    void getAvailableRooms_ShouldNotThrowForEqualTimes() {
        when(roomRepository.findAll()).thenReturn(Collections.singletonList(availableRoom));

        List<Room> result = bookingSystem.getAvailableRooms(futureStart, futureStart);

        assertThat(result).isNotNull();
        verify(roomRepository).findAll();
    }

    @ParameterizedTest
    @MethodSource("provideNullTimeParameters")
    @DisplayName("getAvailableRooms - ska kasta IllegalArgumentException när tidsparametrar är null")
    void getAvailableRooms_ShouldThrowException_WhenTimeParametersNull(LocalDateTime startTime,
                                                                       LocalDateTime endTime) {
        assertThatThrownBy(() -> bookingSystem.getAvailableRooms(startTime, endTime))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Måste ange både start- och sluttid");

        verifyNoInteractions(roomRepository);
    }

    private static Stream<Arguments> provideNullTimeParameters() {
        LocalDateTime now = LocalDateTime.now();
        return Stream.of(
                Arguments.of(null, now.plusHours(2)),
                Arguments.of(now.plusHours(2), null),
                Arguments.of(null, null)
        );
    }

    // ==================== TESTS FÖR cancelBooking ====================

    @Test
    @DisplayName("cancelBooking - ska lyckas avboka en framtida bokning")
    void cancelBooking_ShouldSucceed_WhenBookingInFuture() throws NotificationException {
        Booking booking = new Booking("some-id", ROOM_ID, futureStart, futureEnd);
        availableRoom.addBooking(booking);

        when(roomRepository.findAll()).thenReturn(Collections.singletonList(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doNothing().when(notificationService).sendCancellationConfirmation(any(Booking.class));

        boolean result = bookingSystem.cancelBooking("some-id");

        assertThat(result).isTrue();
        verify(roomRepository).findAll();
        verify(roomRepository).save(availableRoom);
        verify(notificationService).sendCancellationConfirmation(any(Booking.class));
    }

    @Test
    @DisplayName("cancelBooking - ska returnera false när bokningen inte finns")
    void cancelBooking_ShouldReturnFalse_WhenBookingNotFound() throws NotificationException {
        when(roomRepository.findAll()).thenReturn(Collections.singletonList(availableRoom));

        boolean result = bookingSystem.cancelBooking("non-existent-id");

        assertThat(result).isFalse();
        verify(roomRepository).findAll();
        verify(roomRepository, never()).save(any(Room.class));
        verify(notificationService, never()).sendCancellationConfirmation(any(Booking.class));
    }

    @Test
    @DisplayName("cancelBooking - ska returnera false när inga rum finns")
    void cancelBooking_ShouldReturnFalse_WhenNoRoomsExist() throws NotificationException {
        when(roomRepository.findAll()).thenReturn(Collections.emptyList());

        boolean result = bookingSystem.cancelBooking("some-id");

        assertThat(result).isFalse();
        verify(roomRepository).findAll();
        verify(roomRepository, never()).save(any(Room.class));
        verify(notificationService, never()).sendCancellationConfirmation(any(Booking.class));
    }

    @Test
    @DisplayName("cancelBooking - ska kasta IllegalStateException när bokning har startat")
    void cancelBooking_ShouldThrowException_WhenBookingAlreadyStarted() throws NotificationException {
        LocalDateTime pastStart = now.minusHours(2);
        LocalDateTime pastEnd = now.minusHours(1);
        Booking booking = new Booking("some-id", ROOM_ID, pastStart, pastEnd);
        availableRoom.addBooking(booking);

        when(roomRepository.findAll()).thenReturn(Collections.singletonList(availableRoom));

        assertThatThrownBy(() -> bookingSystem.cancelBooking("some-id"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Kan inte avboka påbörjad eller avslutad bokning");

        verify(roomRepository).findAll();
        verify(roomRepository, never()).save(any(Room.class));
        verify(notificationService, never()).sendCancellationConfirmation(any(Booking.class));
    }

    @Test
    @DisplayName("cancelBooking - ska kasta IllegalStateException när bokning pågår nu")
    void cancelBooking_ShouldThrowException_WhenBookingInProgress() throws NotificationException {
        LocalDateTime start = now.minusMinutes(30);
        LocalDateTime end = now.plusMinutes(30);
        Booking booking = new Booking("some-id", ROOM_ID, start, end);
        availableRoom.addBooking(booking);

        when(roomRepository.findAll()).thenReturn(Collections.singletonList(availableRoom));

        assertThatThrownBy(() -> bookingSystem.cancelBooking("some-id"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Kan inte avboka påbörjad eller avslutad bokning");

        verify(roomRepository).findAll();
        verify(roomRepository, never()).save(any(Room.class));
        verify(notificationService, never()).sendCancellationConfirmation(any(Booking.class));
    }

    @Test
    @DisplayName("cancelBooking - ska fortsätta även om notifieringen misslyckas")
    void cancelBooking_ShouldContinue_WhenNotificationFails() throws NotificationException {
        Booking booking = new Booking("some-id", ROOM_ID, futureStart, futureEnd);
        availableRoom.addBooking(booking);

        when(roomRepository.findAll()).thenReturn(Collections.singletonList(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doThrow(new NotificationException("Email service unavailable")).when(notificationService)
                .sendCancellationConfirmation(any(Booking.class));

        boolean result = bookingSystem.cancelBooking("some-id");

        assertThat(result).isTrue();
        verify(notificationService).sendCancellationConfirmation(any(Booking.class));
        verify(roomRepository).save(availableRoom);
    }

    @Test
    @DisplayName("cancelBooking - ska ta bort bokningen från rummet och spara")
    void cancelBooking_ShouldRemoveBookingFromRoomAndSave() throws NotificationException {
        Booking booking = new Booking("some-id", ROOM_ID, futureStart, futureEnd);
        availableRoom.addBooking(booking);

        when(roomRepository.findAll()).thenReturn(Collections.singletonList(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doNothing().when(notificationService).sendCancellationConfirmation(any(Booking.class));

        bookingSystem.cancelBooking("some-id");

        verify(roomRepository).save(any(Room.class));
    }

    @Test
    @DisplayName("cancelBooking - ska kasta IllegalArgumentException när bookingId är null")
    void cancelBooking_ShouldThrowException_WhenBookingIdIsNull() throws NotificationException {
        assertThatThrownBy(() -> bookingSystem.cancelBooking(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Boknings-id kan inte vara null");

        verifyNoInteractions(roomRepository);
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("cancelBooking - ska returnera false när bookingId är tom sträng")
    void cancelBooking_ShouldReturnFalse_WhenBookingIdIsEmpty() throws NotificationException {
        when(roomRepository.findAll()).thenReturn(Collections.singletonList(availableRoom));

        boolean result = bookingSystem.cancelBooking("");

        assertThat(result).isFalse();
        verify(roomRepository).findAll();
        verify(roomRepository, never()).save(any(Room.class));
        verify(notificationService, never()).sendCancellationConfirmation(any(Booking.class));
    }

    // ==================== INTEGRATIONSLIKNANDE TESTER ====================

    @Test
    @DisplayName("bookRoom - fullt flöde med lyckad bokning och notifiering")
    void bookRoom_ShouldCompleteFullFlow_Successfully() throws NotificationException {
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doNothing().when(notificationService).sendBookingConfirmation(any(Booking.class));

        boolean result = bookingSystem.bookRoom(ROOM_ID, futureStart, futureEnd);

        assertThat(result).isTrue();
        verify(roomRepository).findById(ROOM_ID);
        verify(roomRepository).save(availableRoom);
        verify(notificationService).sendBookingConfirmation(any(Booking.class));
    }

    @Test
    @DisplayName("cancelBooking - fullt flöde med lyckad avbokning och notifiering")
    void cancelBooking_ShouldCompleteFullFlow_Successfully() throws NotificationException {
        Booking existingBooking = new Booking("some-id", ROOM_ID, futureStart, futureEnd);
        availableRoom.addBooking(existingBooking);

        when(roomRepository.findAll()).thenReturn(Collections.singletonList(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doNothing().when(notificationService).sendCancellationConfirmation(any(Booking.class));

        boolean result = bookingSystem.cancelBooking("some-id");

        assertThat(result).isTrue();
        verify(roomRepository).findAll();
        verify(roomRepository).save(availableRoom);
        verify(notificationService).sendCancellationConfirmation(any(Booking.class));
    }

    // ==================== UPPDATERAT TEST MED ARGUMENTCAPTOR ====================

    @Test
    @DisplayName("bookRoom följt av cancelBooking - fullt scenario med ArgumentCaptor")
    void bookRoomAndCancelBooking_CompleteScenario() throws NotificationException {
        // Arrange – bokning
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doNothing().when(notificationService).sendBookingConfirmation(any(Booking.class));

        // Act – boka
        boolean bookResult = bookingSystem.bookRoom(ROOM_ID, futureStart, futureEnd);
        assertThat(bookResult).isTrue();

        // Fånga bokningen som skickades till notificationService
        ArgumentCaptor<Booking> bookingCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(notificationService).sendBookingConfirmation(bookingCaptor.capture());
        Booking createdBooking = bookingCaptor.getValue();
        String bookingId = createdBooking.getId();

        // Arrange – avbokning
        when(roomRepository.findAll()).thenReturn(Collections.singletonList(availableRoom));
        doNothing().when(notificationService).sendCancellationConfirmation(any(Booking.class));

        // Act – avboka med det genererade ID:t
        boolean cancelResult = bookingSystem.cancelBooking(bookingId);
        assertThat(cancelResult).isTrue();

        // Assert
        verify(roomRepository, times(2)).save(any(Room.class));
        verify(notificationService).sendBookingConfirmation(any(Booking.class));
        verify(notificationService).sendCancellationConfirmation(any(Booking.class));
    }

    // ==================== TEST FÖR EDGE CASES ====================

    @Test
    @DisplayName("bookRoom - ska fungera med minimal tidsintervall (1 sekund)")
    void bookRoom_ShouldWorkWithMinimalTimeInterval() throws NotificationException {
        LocalDateTime start = now.plusSeconds(1);
        LocalDateTime end = start.plusSeconds(1);
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doNothing().when(notificationService).sendBookingConfirmation(any(Booking.class));

        boolean result = bookingSystem.bookRoom(ROOM_ID, start, end);

        assertThat(result).isTrue();
        verify(roomRepository).findById(ROOM_ID);
        verify(roomRepository).save(availableRoom);
    }

    @Test
    @DisplayName("bookRoom - ska fungera med lång tidsintervall (flera dagar)")
    void bookRoom_ShouldWorkWithLongTimeInterval() throws NotificationException {
        LocalDateTime start = now.plusDays(1);
        LocalDateTime end = start.plusDays(7);
        when(roomRepository.findById(ROOM_ID)).thenReturn(Optional.of(availableRoom));
        doNothing().when(roomRepository).save(any(Room.class));
        doNothing().when(notificationService).sendBookingConfirmation(any(Booking.class));

        boolean result = bookingSystem.bookRoom(ROOM_ID, start, end);

        assertThat(result).isTrue();
        verify(roomRepository).findById(ROOM_ID);
        verify(roomRepository).save(availableRoom);
    }

    @Test
    @DisplayName("getAvailableRooms - ska hantera rum med flera bokningar korrekt")
    void getAvailableRooms_ShouldHandleRoomsWithMultipleBookings() {
        Room busyRoom = new Room("room-999", "Stora salen");
        busyRoom.addBooking(new Booking("b1", "room-999",
                futureStart.minusHours(1), futureStart.plusMinutes(30)));
        busyRoom.addBooking(new Booking("b2", "room-999",
                futureStart.plusMinutes(30), futureEnd.plusHours(1)));

        Room freeRoom = new Room("room-888", "Lilla rummet");
        freeRoom.addBooking(new Booking("b3", "room-888",
                futureEnd.plusHours(1), futureEnd.plusHours(2)));

        List<Room> allRooms = Arrays.asList(busyRoom, freeRoom);
        when(roomRepository.findAll()).thenReturn(allRooms);

        List<Room> result = bookingSystem.getAvailableRooms(futureStart, futureEnd);

        assertThat(result)
                .hasSize(1)
                .containsExactly(freeRoom);
    }
}