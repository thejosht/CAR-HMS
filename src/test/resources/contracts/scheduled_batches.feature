@scheduledBatches
Feature: Scheduled batches through the application facade
  A system task can process eligible hikes together without repeating changes.

  Background:
    Given the batch caller is an authorized system task at Ottawa time "2026-10-30T23:59" using a UTC clock

  Scenario: Close only eligible hikes and keep repeated batches unchanged
    Given there are hikes with expired and future deadlines and terminal statuses
    When the closure batch runs twice
    Then only the expired open and full hikes are closed once

  Scenario Outline: Remind only tomorrow's confirmed participants once
    Given there are hikes on different dates with different statuses
    And batch email delivery is "<delivery>"
    When the reminder batch runs twice
    Then each eligible participant has one reminder with status "<status>"

    Examples:
      | delivery    | status  |
      | available   | SENT    |
      | unavailable | PENDING |

  Scenario: Use the timestamp supplied by the scheduled caller consistently
    Given there are hikes on different dates with different statuses
    And the batch clock advances to Ottawa time "2026-11-03T10:00"
    When the reminder batch runs twice for Ottawa time "2026-10-30T23:59"
    Then each eligible participant has one reminder with status "SENT"

  Scenario Outline: Refuse unauthorized batches before making changes
    Given there are hikes on different dates with different statuses
    When the unauthorized "<operation>" batch is called
    Then the batch is refused without any changes or external calls

    Examples:
      | operation |
      | closure   |
      | reminder  |

  Scenario: Empty batches return empty summaries without side effects
    When both batches run without any hikes
    Then both summaries are empty and no changes are made
