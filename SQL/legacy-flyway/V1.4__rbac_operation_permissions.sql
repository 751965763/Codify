select *
from sys_menu;

select *
from permission where menu_id=35;


5
6
7
8
9
42
49
50
104


select *
from user;

1

select *
from role;

1

select *
from role_permission where role_permission.permission_id in (5,
    6,
7,
8,
9,
42,
49,
50,
104)
;