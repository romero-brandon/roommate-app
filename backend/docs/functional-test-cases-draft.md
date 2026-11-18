# Functional test cases for households and chores

This draft expands selected cases from Sections 5.2, 5.3, 5.5, and 5.7 of the team's Release 1.0 Functional Test Plan. The test IDs match the plan. An asterisk marks a case whose full expected result is already checked by JUnit. Other cases are drafts for manual execution or future automation. The expected results describe Release 1.0 acceptance criteria.

## Test setup

- Give each case fresh users and households. Use Household A with an Owner, an Administrator, Member Maya, and Member Noah. Use Household B with a separate Owner and Member Riley. Add former or unverified users only for the cases that need them.
- Use PostgreSQL and Spring MockMvc for API cases. Sign in through the real login endpoint and keep a separate session for each user. Roll back or clean up the data after each case.
- For browser cases, repeat on the browsers listed in the plan. Check both the visible result and the browser's network response when the case specifies an HTTP status.
- For time-based cases, use a fixed test clock. Check notification delivery with the fake email gateway. Reset both after each test. Treat a missing endpoint, test clock, or gateway as a blocker for the affected check.
- Mark a case as passed only when every expected result is observed. Record the case ID, tested commit, inputs, and actual result for any failure.

## Household and invitations

| Test | Req. | Description | Setup | Expected Result |
| --- | --- | --- | --- | --- |
| HH-1* | Household.Create, Household.Create.Member | Create a household and its owner | Sign in as a verified user. Submit the name ` Our apartment ` and time zone `America/New_York`. | HTTP 201. The returned and stored name is `Our apartment`. The creator has an active Owner membership in the new household. |
| HH-7 | Household.Invite.Generate, BR-5 | Generate an invitation as the Owner | In separate sessions, the Owner, Administrator, and Maya each request an invitation for Household A. Fix the clock to `2026-11-20T15:00:00Z`. | The Owner receives HTTP 201 and a code that expires at `2026-11-27T15:00:00Z`. The Administrator and Maya each receive HTTP 403 `NotOwner`. Exactly one invitation is saved. |
| HH-8 | Household.Join, BR-1 | Join with a valid invitation | The Owner creates a code for Household A. Use it first as an unverified user outside A, then as a verified user outside A. Verify membership from an existing member's session. | The unverified user is refused and gains no membership. The verified user joins as an active Member and appears in A's member list. Exactly one membership is created for that user. |
| HH-9 | Household.Join.Invalid, Household.Invite.Revoke | Reject invalid, expired, and revoked codes | Use a verified outsider with no membership in A. Try a random code, a real code just past its seven-day expiry, and another code after the Owner revokes it. | The random code returns HTTP 404 `InvitationNotFound`. The expired and revoked codes each return HTTP 410 `InvitationExpired`. No attempt creates a membership. |
| HH-10 | Household.ViewMembers | Show active household members and roles | Sign in as Maya. Besides A's four active users, seed one former member of A and one user who belongs only to B. Open A's member list. | Exactly the four active users in A are shown, with each username and role. The former member and the user from B are absent. |

## Chores and assignments

| Test | Req. | Description | Setup | Expected Result |
| --- | --- | --- | --- | --- |
| CH-1 | Chore.Create, Chore.Household | Create an unassigned chore | As A's Administrator, create `Take out trash` with a due date tomorrow, no assignee, and recurrence set to none. Open the chore list as Maya and as Riley in a separate session. | The chore and its occurrence are saved under A. Maya sees the chore as Unassigned. Riley's chore list omits it. |
| CH-2 | Chore.Create | Refuse chore creation by a Member | As Maya, submit the valid inputs described in CH-1 using fresh data. As the Owner, submit an otherwise identical request with a different chore name. | Maya receives HTTP 403 and neither a chore nor an occurrence is saved for her attempt. The Owner's valid request succeeds. |
| CH-3 | Chore.Create.Name | Check field length boundaries | As an Administrator, submit separate requests with names of 1, 2, 60, and 61 characters. Omit the description in these requests. Then submit a valid name with descriptions of 500 and 501 characters. | Names of 2 and 60 characters succeed, as does a 500-character description. A 1- or 61-character name and a 501-character description each return HTTP 422. Rejected requests leave no chore or occurrence. |
| CH-4 | Chore.DueDate, BR-3 | Use the household's local date | Set A's time zone to `America/New_York` and the test clock to `2026-11-20T04:30:00Z`, which is November 19 at 11:30 p.m. in A. As Administrator, submit one chore due November 18 and another due November 19 at 11:45 p.m. local time. | The November 18 request returns HTTP 422 `ValidationError` and saves nothing. The November 19 request succeeds because it is still today in A. |
| CH-6 | Chore.View, Assignment.View | Show all chores and filter to personal assignments | In Household A, seed five pending chores, two assigned to Maya and three assigned elsewhere or unassigned. Seed a sixth chore in B. As Maya, open All Chores and then My Chores. | All Chores shows exactly A's five chores. My Chores shows exactly Maya's two. The chore from B is absent from both views. |
| CH-9 | Assignment.Create | Assign an existing chore | Seed one unassigned chore in A. As Administrator, assign it to Maya. Inspect the saved occurrence and the fake email gateway. | The occurrence is assigned to Maya and changes to Open. Maya receives an assignment email for that chore. |
| CH-10 | Assignment.Member | Reject an assignee from another household | Seed an unassigned chore in A. As Administrator of A, submit an assignment with Riley as the proposed assignee through the API. | The request is rejected. The existing occurrence stays Unassigned and Riley receives no assignment email. |

## Completion and history

| Test | Req. | Description | Setup | Expected Result |
| --- | --- | --- | --- | --- |
| CO-1 | Completion.Mark, Completion.Time, Completion.User | Record a completion by the assignee | Seed an open chore in A assigned to Maya and fix the clock to `2026-11-20T15:00:00Z`. Sign in as Maya and complete the chore. | The chore shows Completed. Its completion record identifies Maya and stores the fixed server timestamp. |
| CO-2 | Completion.User | Record who completed a chore on someone else's behalf | Seed an open chore assigned to Maya. Sign in as A's Administrator and complete it. | The chore shows Completed. The completion record identifies the Administrator and the assignment still identifies Maya. |
| CO-3 | Completion.Mark | Refuse completion by an unrelated Member | Seed an open chore in A assigned to Maya. In Noah's session, try to complete it. Then read it again as Maya. | Noah receives HTTP 403. The chore is still open and has no completion record or timestamp. |
| CO-4 | Completion.Status | Distinguish pending and completed chores | Seed one open chore and one completed chore in A. As a Member, open the chore list and switch from Pending Chores to Completed Chores. | The pending view shows the open chore with a pending label. The completed view shows the completed chore with a check mark and muted styling. |
| CO-7 | Reliability-1 | Keep a completion after a new login | Complete an assigned chore as Maya. Log out, then log in again in a new session. Open the completed list and History. | The chore remains Completed, and its original completion is still present in History. |

## Access checks

| Test | Req. | Description | Setup | Expected Result |
| --- | --- | --- | --- | --- |
| SEC-1 | SE-1, SE-2 | Require login on household routes | Send each implemented household API request without a session. Include create and detail, invite creation and revocation, join, the current members and chores reads, chore creation, and completion. Use valid request bodies and seeded records for writes. | Every request returns HTTP 401 `Unauthenticated`. Responses expose no household data and saved records are unchanged. Repeat for newly implemented household routes before release. |
| SEC-2 | SE-3, SE-5, Household.Access | Reject cross-household access | Sign in as the Owner of B. For the implemented endpoints that take a household or chore ID, use a household, invitation, and pending chore belonging to A. Include a successful read of B as the control. | The request for B succeeds. Each attempt involving A returns HTTP 404 without exposing A's data. A's invitation and chore records are unchanged. |

## Coverage notes for this checkout

- `HouseholdControllerTests` and `HouseholdServiceTests` cover HH-1. The existing current-household integration test exercises member retrieval and the chore create, list, and complete flow. Its assertions cover part of HH-10, CH-1, and CO-1. The current member response contains the user ID and name, and the completion path sets a timestamp. The full acceptance cases above also require roles and the identity of the person who completed the chore.
- HH-8, CH-2, CH-4, CH-10, CO-3, and the completion portion of SEC-2 are useful early regression cases. Code review shows missing checks for invitee verification, chore creation role, the household-local date, assignee membership, or completion permissions. These are observations from review, pending execution of the cases.
- The current chore list has Pending and Completed filters. CH-6's My Chores filter and CO-7's History check need those features to be available before their full browser cases can run.
