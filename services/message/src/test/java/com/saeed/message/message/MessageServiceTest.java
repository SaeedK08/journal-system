package com.saeed.message.message;

import com.saeed.message.client.UserClient;
import com.saeed.message.client.dto.UserDto;
import com.saeed.message.common.exception.ForbiddenException;
import com.saeed.message.common.security.CurrentUser;
import com.saeed.message.common.security.Role;
import com.saeed.message.message.dto.MessageResponse;
import com.saeed.message.message.dto.Recipient;
import com.saeed.message.message.dto.ReplyRequest;
import com.saeed.message.message.dto.SendMessageRequest;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessageServiceTest {

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private UserClient userClient;

    @InjectMocks
    private MessageService messageService;

    private UUID patientId;
    private UUID doctorId;
    private UUID staffId;
    private CurrentUser patientUser;
    private CurrentUser doctorCurrentUser;
    private CurrentUser staffCurrentUser;
    private UserDto doctorDto;
    private UserDto staffDto;

    @BeforeEach
    void setUp() {
        patientId = UUID.randomUUID();
        doctorId = UUID.randomUUID();
        staffId = UUID.randomUUID();

        patientUser = new CurrentUser(patientId, Role.PATIENT, "patient-fhir-1", "Emma Gustafsson");
        doctorCurrentUser = new CurrentUser(doctorId, Role.DOCTOR, "doc-fhir-1", "Viktor Bergman");
        staffCurrentUser = new CurrentUser(staffId, Role.STAFF, "staff-fhir-1", "Anna Sköterska");

        doctorDto = new UserDto(doctorId, "Viktor", "Bergman", Role.DOCTOR);
        staffDto = new UserDto(staffId, "Anna", "Sköterska", Role.STAFF);
    }

    // =========================================================================
    // 1. Validation & Edge Cases for sendMessage()
    // =========================================================================

    @Test
    void sendMessage_whenRequestIsNull_shouldThrowIllegalArgumentException() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                messageService.sendMessage(patientUser, null));
        assertEquals("Request body cannot be null", ex.getMessage());
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_whenRecipientIsNull_shouldThrowIllegalArgumentException() {
        SendMessageRequest request = new SendMessageRequest(null, "Subject", "Content");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                messageService.sendMessage(patientUser, request));
        assertEquals("Recipient cannot be null", ex.getMessage());
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_whenSubjectIsBlankOrNull_shouldThrowIllegalArgumentException() {
        SendMessageRequest nullSubject = new SendMessageRequest(doctorId, null, "Content");
        IllegalArgumentException ex1 = assertThrows(IllegalArgumentException.class, () ->
                messageService.sendMessage(patientUser, nullSubject));
        assertEquals("Subject cannot be blank", ex1.getMessage());

        SendMessageRequest blankSubject = new SendMessageRequest(doctorId, "    ", "Content");
        IllegalArgumentException ex2 = assertThrows(IllegalArgumentException.class, () ->
                messageService.sendMessage(patientUser, blankSubject));
        assertEquals("Subject cannot be blank", ex2.getMessage());
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_whenSubjectExceeds150Chars_shouldThrowIllegalArgumentException() {
        String longSubject = "A".repeat(151);
        SendMessageRequest request = new SendMessageRequest(doctorId, longSubject, "Content");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                messageService.sendMessage(patientUser, request));
        assertEquals("Subject cannot exceed 150 characters", ex.getMessage());
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_whenSubjectIsExactly150Chars_shouldSucceed() {
        String exact150Subject = "A".repeat(150);
        SendMessageRequest request = new SendMessageRequest(doctorId, exact150Subject, "Content");

        when(userClient.getUserById(doctorId, patientUser)).thenReturn(Optional.of(doctorDto));
        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MessageResponse response = messageService.sendMessage(patientUser, request);
        assertNotNull(response);
        assertEquals(150, response.subject().length());
        assertEquals("Emma Gustafsson", response.senderName());
        assertEquals("Viktor Bergman", response.recipientName());
    }

    @Test
    void sendMessage_whenContentIsBlankOrNull_shouldThrowIllegalArgumentException() {
        SendMessageRequest nullContent = new SendMessageRequest(doctorId, "Subj", null);
        IllegalArgumentException ex1 = assertThrows(IllegalArgumentException.class, () ->
                messageService.sendMessage(patientUser, nullContent));
        assertEquals("Content cannot be blank", ex1.getMessage());

        SendMessageRequest blankContent = new SendMessageRequest(doctorId, "Subj", "   ");
        IllegalArgumentException ex2 = assertThrows(IllegalArgumentException.class, () ->
                messageService.sendMessage(patientUser, blankContent));
        assertEquals("Content cannot be blank", ex2.getMessage());
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_whenSenderIsDoctor_shouldThrowForbiddenException() {
        SendMessageRequest request = new SendMessageRequest(patientId, "Hej", "Text");

        ForbiddenException ex = assertThrows(ForbiddenException.class, () ->
                messageService.sendMessage(doctorCurrentUser, request));

        assertEquals("Only patients can initiate new messages", ex.getMessage());
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_whenSenderIsStaff_shouldThrowForbiddenException() {
        SendMessageRequest request = new SendMessageRequest(patientId, "Hej", "Text");

        ForbiddenException ex = assertThrows(ForbiddenException.class, () ->
                messageService.sendMessage(staffCurrentUser, request));

        assertEquals("Only patients can initiate new messages", ex.getMessage());
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_whenRecipientIsSelf_shouldThrowIllegalArgumentException() {
        SendMessageRequest request = new SendMessageRequest(patientId, "Anteckning", "Minnesanteckning");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                messageService.sendMessage(patientUser, request));

        assertEquals("Cannot send message to yourself", ex.getMessage());
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_whenRecipientNotFound_shouldThrowEntityNotFoundException() {
        UUID unknownId = UUID.randomUUID();
        SendMessageRequest request = new SendMessageRequest(unknownId, "Fråga", "Hjälp");
        when(userClient.getUserById(unknownId, patientUser)).thenReturn(Optional.empty());

        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () ->
                messageService.sendMessage(patientUser, request));

        assertTrue(ex.getMessage().contains("Recipient not found"));
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_whenRecipientIsAnotherPatient_shouldThrowForbiddenException() {
        UUID otherPatientId = UUID.randomUUID();
        UserDto otherPatient = new UserDto(otherPatientId, "Nils", "Scott", Role.PATIENT);

        SendMessageRequest request = new SendMessageRequest(otherPatientId, "Hej", "Text");
        when(userClient.getUserById(otherPatientId, patientUser)).thenReturn(Optional.of(otherPatient));

        ForbiddenException ex = assertThrows(ForbiddenException.class, () ->
                messageService.sendMessage(patientUser, request));

        assertEquals("Patients can only message clinical staff", ex.getMessage());
        verifyNoInteractions(messageRepository);
    }

    @Test
    void sendMessage_whenRecipientIsStaff_shouldSucceed() {
        SendMessageRequest request = new SendMessageRequest(staffId, "Fråga till sköterska", "Behöver receptförnyelse");

        when(userClient.getUserById(staffId, patientUser)).thenReturn(Optional.of(staffDto));
        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MessageResponse response = messageService.sendMessage(patientUser, request);

        assertNotNull(response);
        assertEquals(staffId, response.recipientId());
        assertEquals("Anna Sköterska", response.recipientName());
        assertEquals("Emma Gustafsson", response.senderName());
    }

    @Test
    void sendMessage_whenValid_shouldSaveAndReturnResponse() {
        SendMessageRequest request = new SendMessageRequest(doctorId, "Fråga om medicin", "Hur ska jag ta den?");

        when(userClient.getUserById(doctorId, patientUser)).thenReturn(Optional.of(doctorDto));
        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MessageResponse response = messageService.sendMessage(patientUser, request);

        assertNotNull(response);
        assertEquals("Fråga om medicin", response.subject());
        assertEquals("Hur ska jag ta den?", response.content());
        assertEquals(patientId, response.senderId());
        assertEquals(doctorId, response.recipientId());
        assertEquals("Emma Gustafsson", response.senderName());
        assertEquals("Viktor Bergman", response.recipientName());
        assertNotNull(response.conversationId());

        verify(messageRepository, times(1)).save(any(Message.class));
    }

    // =========================================================================
    // 2. Validation & Edge Cases for reply()
    // =========================================================================

    @Test
    void reply_whenRequestOrContentIsBlank_shouldThrowIllegalArgumentException() {
        UUID messageId = UUID.randomUUID();

        IllegalArgumentException ex1 = assertThrows(IllegalArgumentException.class, () ->
                messageService.reply(patientUser, messageId, null));
        assertEquals("Request body cannot be blank", ex1.getMessage());

        IllegalArgumentException ex2 = assertThrows(IllegalArgumentException.class, () ->
                messageService.reply(patientUser, messageId, new ReplyRequest(null)));
        assertEquals("Request body cannot be blank", ex2.getMessage());

        IllegalArgumentException ex3 = assertThrows(IllegalArgumentException.class, () ->
                messageService.reply(patientUser, messageId, new ReplyRequest("   ")));
        assertEquals("Request body cannot be blank", ex3.getMessage());
        verifyNoInteractions(messageRepository);
    }

    @Test
    void reply_whenOriginalMessageNotFound_shouldThrowEntityNotFoundException() {
        UUID messageId = UUID.randomUUID();
        ReplyRequest request = new ReplyRequest("Svar");
        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());

        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () ->
                messageService.reply(doctorCurrentUser, messageId, request));

        assertTrue(ex.getMessage().contains("Message not found"));
    }

    @Test
    void reply_whenUserIsNotParticipant_shouldThrowForbiddenException() {
        UUID conversationId = UUID.randomUUID();
        Message original = new Message(conversationId, patientId, "Emma Gustafsson", doctorId, "Viktor Bergman", "Fråga", "Hjälp");
        UUID messageId = UUID.randomUUID();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(original));

        CurrentUser intruder = new CurrentUser(UUID.randomUUID(), Role.PATIENT, "intruder-fhir", "Obehörig Patient");
        ReplyRequest request = new ReplyRequest("Tjuvlyssnare svarar");

        ForbiddenException ex = assertThrows(ForbiddenException.class, () ->
                messageService.reply(intruder, messageId, request));

        assertEquals("Not authorized to reply to this conversation", ex.getMessage());
        verify(messageRepository, never()).save(any());
    }

    @Test
    void reply_whenDoctorRepliesToPatient_shouldSetRecipientToPatientAndPrefixSubject() {
        UUID conversationId = UUID.randomUUID();
        Message original = new Message(conversationId, patientId, "Emma Gustafsson", doctorId, "Viktor Bergman", "Fråga om medicin", "Innehåll");
        UUID messageId = UUID.randomUUID();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(original));
        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ReplyRequest request = new ReplyRequest("Ta tabletten till frukost.");

        MessageResponse response = messageService.reply(doctorCurrentUser, messageId, request);

        assertNotNull(response);
        assertEquals(conversationId, response.conversationId(), "Reply must retain original conversationId");
        assertEquals(doctorId, response.senderId());
        assertEquals("Viktor Bergman", response.senderName());
        assertEquals(patientId, response.recipientId(), "Recipient must be switched to original sender");
        assertEquals("Emma Gustafsson", response.recipientName());
        assertEquals("Sv: Fråga om medicin", response.subject());
        assertEquals("Ta tabletten till frukost.", response.content());
    }

    @Test
    void reply_whenOriginalSenderRepliesAgain_shouldKeepDoctorAsRecipient() {
        UUID conversationId = UUID.randomUUID();
        Message original = new Message(conversationId, patientId, "Emma Gustafsson", doctorId, "Viktor Bergman", "Fråga om medicin", "Glömde nämna dosen");
        UUID messageId = UUID.randomUUID();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(original));
        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ReplyRequest request = new ReplyRequest("Jag tar 10mg.");

        MessageResponse response = messageService.reply(patientUser, messageId, request);

        assertNotNull(response);
        assertEquals(patientId, response.senderId());
        assertEquals("Emma Gustafsson", response.senderName());
        assertEquals(doctorId, response.recipientId());
        assertEquals("Viktor Bergman", response.recipientName());
        assertEquals("Sv: Fråga om medicin", response.subject());
    }

    @Test
    void reply_whenOriginalAlreadyHasPrefix_shouldNotStackPrefixes() {
        UUID conversationId = UUID.randomUUID();
        Message originalWithPrefix = new Message(conversationId, doctorId, "Viktor Bergman", patientId, "Emma Gustafsson", "Sv: Fråga om medicin", "Ta till frukost");
        UUID messageId = UUID.randomUUID();

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(originalWithPrefix));
        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ReplyRequest request = new ReplyRequest("Tack för hjälpen!");

        MessageResponse response = messageService.reply(patientUser, messageId, request);

        assertEquals("Sv: Fråga om medicin", response.subject(), "Must not accumulate 'Sv: Sv: '");
    }

    // =========================================================================
    // 3. Tests for getInbox() & getSent()
    // =========================================================================

    @Test
    void getInbox_whenUserHasMessages_shouldReturnOrderedResponses() {
        Message msg1 = new Message(UUID.randomUUID(), doctorId, "Viktor Bergman", patientId, "Emma Gustafsson", "Svar 1", "Innehåll 1");
        Message msg2 = new Message(UUID.randomUUID(), staffId, "Anna Sköterska", patientId, "Emma Gustafsson", "Svar 2", "Innehåll 2");

        when(messageRepository.findByRecipientIdOrderBySentAtDesc(patientId)).thenReturn(List.of(msg1, msg2));

        List<MessageResponse> inbox = messageService.getInbox(patientId);

        assertEquals(2, inbox.size());
        assertEquals("Viktor Bergman", inbox.get(0).senderName());
        assertEquals("Anna Sköterska", inbox.get(1).senderName());
    }

    @Test
    void getInbox_whenEmpty_shouldReturnEmptyList() {
        when(messageRepository.findByRecipientIdOrderBySentAtDesc(patientId)).thenReturn(List.of());

        List<MessageResponse> inbox = messageService.getInbox(patientId);

        assertTrue(inbox.isEmpty());
    }

    @Test
    void getSent_shouldReturnOrderedResponses() {
        Message sentMsg = new Message(UUID.randomUUID(), patientId, "Emma Gustafsson", doctorId, "Viktor Bergman", "Fråga", "Hjälp");

        when(messageRepository.findBySenderIdOrderBySentAtDesc(patientId)).thenReturn(List.of(sentMsg));

        List<MessageResponse> sent = messageService.getSent(patientId);

        assertEquals(1, sent.size());
        assertEquals("Emma Gustafsson", sent.getFirst().senderName());
        assertEquals("Viktor Bergman", sent.getFirst().recipientName());
    }

    // =========================================================================
    // 4. Tests for getConversation()
    // =========================================================================

    @Test
    void getConversation_whenNotFoundOrEmpty_shouldThrowEntityNotFoundException() {
        UUID conversationId = UUID.randomUUID();
        when(messageRepository.findByConversationIdOrderBySentAtAsc(conversationId)).thenReturn(List.of());

        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () ->
                messageService.getConversation(conversationId, patientUser));

        assertTrue(ex.getMessage().contains("Conversation not found"));
    }

    @Test
    void getConversation_whenUserIsNotParticipant_shouldThrowForbiddenException() {
        UUID conversationId = UUID.randomUUID();
        Message msg = new Message(conversationId, patientId, "Emma Gustafsson", doctorId, "Viktor Bergman", "Fråga", "Text");

        when(messageRepository.findByConversationIdOrderBySentAtAsc(conversationId))
                .thenReturn(List.of(msg));

        CurrentUser outsider = new CurrentUser(UUID.randomUUID(), Role.PATIENT, "outsider-fhir", "Obehörig");

        ForbiddenException ex = assertThrows(ForbiddenException.class, () ->
                messageService.getConversation(conversationId, outsider));

        assertEquals("Not authorized to view this conversation", ex.getMessage());
    }

    @Test
    void getConversation_whenUserIsParticipant_shouldReturnThread() {
        UUID conversationId = UUID.randomUUID();
        Message msg1 = new Message(conversationId, patientId, "Emma Gustafsson", doctorId, "Viktor Bergman", "Fråga", "Text");
        Message msg2 = new Message(conversationId, doctorId, "Viktor Bergman", patientId, "Emma Gustafsson", "Sv: Fråga", "Svar");

        when(messageRepository.findByConversationIdOrderBySentAtAsc(conversationId))
                .thenReturn(List.of(msg1, msg2));

        // Both sender (patient) and recipient (doctor) must be able to view
        List<MessageResponse> threadPatient = messageService.getConversation(conversationId, patientUser);
        assertEquals(2, threadPatient.size());

        List<MessageResponse> threadDoctor = messageService.getConversation(conversationId, doctorCurrentUser);
        assertEquals(2, threadDoctor.size());
    }

    // =========================================================================
    // 5. Tests for getRecipients()
    // =========================================================================

    @Test
    void getRecipients_whenCallerIsNotPatient_shouldThrowForbiddenException() {
        ForbiddenException exDoc = assertThrows(ForbiddenException.class, () ->
                messageService.getRecipients(doctorCurrentUser));
        assertEquals("Only patients can query available recipients", exDoc.getMessage());

        ForbiddenException exStaff = assertThrows(ForbiddenException.class, () ->
                messageService.getRecipients(staffCurrentUser));
        assertEquals("Only patients can query available recipients", exStaff.getMessage());

        verifyNoInteractions(userClient);
    }

    @Test
    void getRecipients_whenCallerIsPatient_shouldReturnDoctorsAndStaff() {
        when(userClient.getRecipients(patientUser))
                .thenReturn(List.of(
                        new Recipient(doctorId, "Viktor", "Bergman", Role.DOCTOR),
                        new Recipient(staffId, "Anna", "Sköterska", Role.STAFF)
                ));

        List<Recipient> recipients = messageService.getRecipients(patientUser);

        assertEquals(2, recipients.size());
        assertEquals("Viktor", recipients.get(0).firstName());
        assertEquals(Role.DOCTOR, recipients.get(0).role());
        assertEquals("Anna", recipients.get(1).firstName());
        assertEquals(Role.STAFF, recipients.get(1).role());
    }
}
