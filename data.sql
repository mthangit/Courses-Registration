create table student
(
    id         int auto_increment
        primary key,
    name       varchar(100)                        null,
    created_at timestamp default CURRENT_TIMESTAMP null
);

create table courses
(
    id         int auto_increment
        primary key,
    name       varchar(255)                        null,
    slots      int       default 30                null,
    created_at timestamp default CURRENT_TIMESTAMP null
);

create table registration
(
    id                    int auto_increment
        primary key,
    student_id            int                                 null,
    courses_id            int                                 null,
    registration_datetime timestamp default CURRENT_TIMESTAMP null,
    status                varchar(20)                         null,
    created_at            timestamp default CURRENT_TIMESTAMP null,
    updated_at            timestamp default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP,
    constraint registration_courses_id_fk
        foreign key (courses_id) references courses (id),
    constraint registration_student_id_fk
        foreign key (student_id) references student (id)
);
