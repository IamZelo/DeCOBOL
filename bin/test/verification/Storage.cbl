       IDENTIFICATION DIVISION.
       PROGRAM-ID. STORAGEPROBE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01 A PIC X(5) VALUE 'ABC'.
       01 B PIC X(5) VALUE ' X Y '.
       01 C PIC X(3) VALUE SPACES.
       01 D PIC X(3) VALUE 'LONG'.
       01 P PIC S9(3)V99 VALUE +12.30.
       01 N PIC S9(3)V99 VALUE -12.30.
       01 U PIC 9(3)V99 VALUE 12.30.
       01 Z PIC 9(3)V99 VALUE ZERO.
       PROCEDURE DIVISION.
           DISPLAY '[' A '][' B '][' C '][' D ']'.
           DISPLAY P '|' N '|' U '|' Z.
           DISPLAY 0012.30.
           STOP RUN.
