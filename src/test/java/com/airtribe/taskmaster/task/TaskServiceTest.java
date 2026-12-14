package com.airtribe.taskmaster.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.airtribe.taskmaster.attachment.AttachmentRepository;
import com.airtribe.taskmaster.attachment.FileStorage;
import com.airtribe.taskmaster.common.BadRequestException;
import com.airtribe.taskmaster.common.ForbiddenException;
import com.airtribe.taskmaster.common.NotFoundException;
import com.airtribe.taskmaster.notification.TaskEvent;
import com.airtribe.taskmaster.task.TaskDtos.CreateTaskRequest;
import com.airtribe.taskmaster.task.TaskDtos.UpdateTaskRequest;
import com.airtribe.taskmaster.team.Team;
import com.airtribe.taskmaster.team.TeamService;
import com.airtribe.taskmaster.user.User;
import com.airtribe.taskmaster.user.UserRepository;
import com.airtribe.taskmaster.user.UserService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock TaskRepository tasks;
    @Mock UserRepository users;
    @Mock UserService userService;
    @Mock TeamService teamService;
    @Mock ApplicationEventPublisher events;
    @Mock AttachmentRepository attachments;
    @Mock FileStorage fileStorage;

    TaskService service;
    User owner;
    User creator;
    User assignee;
    User other;
    Team team;

    @BeforeEach
    void setUp() {
        service = new TaskService(tasks, users, userService, teamService, events, attachments, fileStorage);
        owner = user(1L, "Owner");
        creator = user(2L, "Creator");
        assignee = user(3L, "Assignee");
        other = user(4L, "Other");
        team = new Team("Team", null, owner, "CODE123456");
        ReflectionTestUtils.setField(team, "id", 100L);
    }

    @Test
    void personalTaskIsVisibleOnlyToCreatorAndAssignee() {
        Task t = new Task("t", null, null, null, creator, null);
        t.setAssignee(creator);
        assertThat(service.canView(t, creator.getId())).isTrue();
        assertThat(service.canView(t, other.getId())).isFalse();
    }

    @Test
    void teamTaskIsVisibleToMembers() {
        Task t = new Task("t", null, null, null, creator, team);
        when(teamService.isMember(100L, other.getId())).thenReturn(true);
        assertThat(service.canView(t, other.getId())).isTrue();
    }

    @Test
    void creatorAssigneeAndTeamOwnerCanModifyButOthersCannot() {
        Task t = new Task("t", null, null, null, creator, team);
        t.setAssignee(assignee);
        assertThat(service.canModify(t, creator.getId())).isTrue();
        assertThat(service.canModify(t, assignee.getId())).isTrue();
        assertThat(service.canModify(t, owner.getId())).isTrue();
        assertThat(service.canModify(t, other.getId())).isFalse();
    }

    @Test
    void invisibleTaskIsReportedAsNotFound() {
        Task t = withId(new Task("t", null, null, null, creator, null), 7L);
        when(tasks.findWithRefsById(7L)).thenReturn(Optional.of(t));
        assertThatThrownBy(() -> service.get(7L, other.getId())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void visibleButNotModifiableIsForbidden() {
        Task t = withId(new Task("t", null, null, null, creator, team), 7L);
        when(tasks.findWithRefsById(7L)).thenReturn(Optional.of(t));
        when(teamService.isMember(100L, other.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.update(7L, other.getId(),
                new UpdateTaskRequest("x", null, null, null, null))).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void creatingATeamTaskAssignedToSomeoneElsePublishesAnAssignedEvent() {
        when(userService.require(creator.getId())).thenReturn(creator);
        var membership = org.mockito.Mockito.mock(com.airtribe.taskmaster.team.TeamMembership.class);
        when(membership.getTeam()).thenReturn(team);
        when(teamService.requireMembership(100L, creator.getId())).thenReturn(membership);
        when(teamService.isMember(100L, assignee.getId())).thenReturn(true);
        when(users.findById(assignee.getId())).thenReturn(Optional.of(assignee));
        when(tasks.save(any(Task.class))).thenAnswer(inv -> withId(inv.getArgument(0), 9L));

        service.create(creator.getId(), new CreateTaskRequest("Do it", null, null, TaskPriority.HIGH, 100L,
                assignee.getId()));

        ArgumentCaptor<TaskEvent> captor = ArgumentCaptor.forClass(TaskEvent.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo(TaskEvent.Type.TASK_ASSIGNED);
        assertThat(captor.getValue().recipientIds()).containsExactly(assignee.getId());
    }

    @Test
    void assigningToANonMemberIsRejected() {
        Task t = withId(new Task("t", null, null, null, creator, team), 7L);
        when(tasks.findWithRefsById(7L)).thenReturn(Optional.of(t));
        when(teamService.isMember(100L, creator.getId())).thenReturn(true);
        when(teamService.isMember(100L, other.getId())).thenReturn(false);
        assertThatThrownBy(() -> service.assign(7L, creator.getId(), other.getId()))
                .isInstanceOf(BadRequestException.class);
        verify(events, never()).publishEvent(any());
    }

    @Test
    void completingSetsCompletedAtAndNotifiesStakeholdersExceptActor() {
        Task t = withId(new Task("t", null, null, null, creator, null), 7L);
        t.setAssignee(creator);
        when(tasks.findWithRefsById(7L)).thenReturn(Optional.of(t));
        when(userService.require(creator.getId())).thenReturn(creator);

        var result = service.complete(7L, creator.getId());

        assertThat(result.status()).isEqualTo(TaskStatus.COMPLETED);
        assertThat(result.completedAt()).isNotNull();
        verify(events, never()).publishEvent(any()); // the only stakeholder is the actor
    }

    @Test
    void onlyCreatorOrOwnerCanDelete() {
        Task t = withId(new Task("t", null, null, null, creator, team), 7L);
        t.setAssignee(assignee);
        when(tasks.findWithRefsById(7L)).thenReturn(Optional.of(t));
        when(teamService.isMember(100L, assignee.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.delete(7L, assignee.getId())).isInstanceOf(ForbiddenException.class);
        verify(tasks, never()).delete(any(Task.class));
    }

    @Test
    void sortWhitelistAndDefaults() {
        Pageable unsorted = TaskService.sanitise(PageRequest.of(0, 10));
        assertThat(unsorted.getSort().toList()).extracting(Sort.Order::getProperty).containsExactly("createdAt", "id");

        Pageable sorted = TaskService.sanitise(PageRequest.of(1, 5, Sort.by("dueDate")));
        assertThat(sorted.getSort().toList()).extracting(Sort.Order::getProperty).containsExactly("dueDate", "id");
        assertThat(sorted.getPageNumber()).isEqualTo(1);

        assertThatThrownBy(() -> TaskService.sanitise(PageRequest.of(0, 5, Sort.by("creator.passwordHash"))))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void priorityConverterRoundTrips() {
        var converter = new TaskPriority.RankConverter();
        for (TaskPriority p : TaskPriority.values()) {
            assertThat(converter.convertToEntityAttribute(converter.convertToDatabaseColumn(p))).isEqualTo(p);
        }
        assertThat(TaskPriority.URGENT.rank()).isGreaterThan(TaskPriority.LOW.rank());
    }

    private static User user(Long id, String name) {
        User u = new User(name.toLowerCase() + "@example.com", "hash", name);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private static Task withId(Task t, Long id) {
        ReflectionTestUtils.setField(t, "id", id);
        return t;
    }
}
