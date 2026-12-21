       IDENTIFICATION DIVISION.
       PROGRAM-ID. ASTBAD.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01 GROUP-A.
          05 ITEM PIC 9.
       01 GROUP-B.
          05 ITEM PIC 9.
       PROCEDURE DIVISION.
           MOVE ITEM TO MISSING-FIELD.
           ACCEPT ITEM.
           IF ITEM = 1
               IF ITEM = 2
                   DISPLAY 'T'
               ELSE
                   DISPLAY 'F'
               END-IF
           END-IF.
           STOP RUN.
