INSERT INTO department (id, name, location) VALUES
  (1, 'Engineering', 'Seattle'),
  (2, 'Sales', 'New York'),
  (3, 'Support', 'Austin');

INSERT INTO employee (id, first_name, last_name, email, status, salary, hired_on, department_id) VALUES
  (1, 'Ada',    'Lovelace', 'ada@example.com',      'ACTIVE',     145000, '2015-03-01', 1),
  (2, 'Alan',   'Turing',   'alan@example.com',     'ON_LEAVE',   132000, '2017-07-15', 1),
  (3, 'Grace',  'Hopper',   'grace@example.org',    'ACTIVE',     160000, '2012-01-09', 1),
  (4, 'John',   'Smith',    'john.smith@corp.com',  'ACTIVE',      72000, '2021-05-20', 2),
  (5, 'Jane',   'Smithson', 'jane@corp.com',        'TERMINATED',  68000, '2019-11-02', 2),
  (6, 'Linus',  'Torvalds', 'linus@example.org',    'ACTIVE',      98000, '2023-02-27', 3),
  (7, 'Margaret','Hamilton','margaret@example.com', 'ACTIVE',     155000, '2014-09-30', 1),
  (8, 'Ken',    'Thompson', 'ken@corp.com',         'ON_LEAVE',    88000, '2020-06-01', 3);

INSERT INTO employee_skill (employee_id, name, years) VALUES
  (1, 'math', 20), (1, 'java', 6),
  (2, 'math', 15), (2, 'crypto', 9),
  (3, 'cobol', 25), (3, 'java', 3),
  (4, 'negotiation', 4),
  (5, 'negotiation', 8), (5, 'crm', 5),
  (6, 'c', 30), (6, 'git', 19),
  (7, 'assembly', 22), (7, 'java', 10),
  (8, 'c', 40), (8, 'unix', 35);
