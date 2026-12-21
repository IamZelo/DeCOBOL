       IDENTIFICATION DIVISION.
       PROGRAM-ID. ASTFLOW.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01 GROUP-A.
          05 ITEM PIC 9 VALUE 1.
       01 GROUP-B.
          05 ITEM PIC 9 VALUE 2.
       01 RESULT-N PIC 9(3).
       PROCEDURE DIVISION.
       MAIN-SECTION SECTION.
       MAIN-PARA.
           DISPLAY 'BEGIN'.
           MOVE ITEM OF GROUP-A TO RESULT-N.
           ADD 1 TO RESULT-N.
           SUBTRACT 1 FROM RESULT-N.
           COMPUTE RESULT-N = RESULT-N + 1.
           IF RESULT-N > 0
               DISPLAY 'YES'
           ELSE
               DISPLAY 'NO'
           END-IF.
           PERFORM NEXT-PARA.
       NEXT-PARA.
           GOBACK.
