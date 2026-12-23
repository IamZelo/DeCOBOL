       IDENTIFICATION DIVISION.
       PROGRAM-ID. GENVALUES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01 GROUP-A.
          05 ITEM PIC X(5) VALUE 'ABC'.
          05 SPACE-TEXT PIC X(5) VALUE ' X Y '.
       01 GROUP-B.
          05 ITEM PIC X(3) VALUE 'XYZ'.
       01 P PIC S9(3)V99 VALUE +12.30.
       01 N PIC S9(3)V99 VALUE -12.30.
       01 U PIC 9(3)V99 VALUE 12.30.
       01 Z PIC 9(3)V99 VALUE 0.
       01 I PIC 9(3) VALUE 0.
       PROCEDURE DIVISION.
           DISPLAY '[' ITEM OF GROUP-A '][' SPACE-TEXT
               OF GROUP-A '][' ITEM OF GROUP-B ']'.
           DISPLAY P '|' N '|' U '|' Z '|' I.
           DISPLAY 0012.30.
           DISPLAY +0012.30 '|' -0012.30.
           STOP RUN.
