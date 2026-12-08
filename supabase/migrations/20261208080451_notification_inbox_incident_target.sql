alter table public.notification_inbox
    drop constraint notification_inbox_target_type_check,
    add constraint notification_inbox_target_type_check
        check (target_type in ('EVENT', 'ACADEMIC', 'HOUSING', 'SYSTEM', 'INCIDENT'));

update public.notification_inbox as inbox
set target_type = 'INCIDENT', target_id = source.target_id
from public.notifications as source
where inbox.source_table = 'notifications'
    and inbox.source_id = source.id
    and inbox.target_type <> 'INCIDENT'
    and source.type in ('INCIDENT_SUBMITTED', 'INCIDENT_STATUS_UPDATED', 'INCIDENT_RESOLVED', 'INCIDENT_REJECTED');
