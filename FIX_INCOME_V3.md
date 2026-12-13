correct the PPF section and add a forecasting section for PPF and EPF.
1. please find my current and last financial year PPF statement as reference for correction to the PPF section, the file names are PPFstatement31607816351_01042026_13122026.pdf and PPFstatement31607816351_01042025_31032026.pdf.
2. please use minimal fields for PPF to capture in system for header information in order to setup up PPF as Account Open Date, Account Maturity Date, Nominee, Account Status, Account Number, Bank Name
3. Bank Name should auto populate in drop down from client's bank data setup, so provide a provision to confirm which bank account the PPF account to be setup, note client may have same bank with multiple bank account number, one for savings and another for PPF.
4. Interest Rate, like EPF, please create separate section for PPF Interest Rate, it may change time to time hence the interest percentage will be taken for calculation for the period it defined. lets give you an example, we have two interest rate one defined for 1-April-2022 as 7% and another one recorded on 1-april-2025 is 7.1%, when user wanted to check PPF balance, like EPF, for year 2022-2023 or 2023-2024, the interest % would be taken as 7% for that calculation. but when client wanted to check ppf balance for current financial year or 2025-2026 or 2026-2027 then it should be taken 7.1%. Like EPF, the PPF ineterst should be calculated at financial year 31-March, report should be updated with contribution + carry forward from last year and interest which will be carry forward to next financial year
5. please read all the information for the both the PDF file and design an effective process to manage PPF data in my system. code design should be followed existing code design.
6. Please use all pages as responsive.
   7.  Can you modify the navigation like below i.e. Fixed Income -> PROVIDENT FUND - EPF, Fixed Income -> PROVIDENT FUND - PPF, right now its all open which confuese and not looks professional.
       Fixed Income
           PROVIDENT FUND - EPF
             Feed/Sync EPF Account
             Log EPF contribution
             EPF Returns and Balance
           PROVIDENT FUND - PPF
             Setup PPF Account
             Deposit Into PPF
             PPF Returns and Maturity

8. Can you add a Forcast Section for PPF and EPF in page "PPF Returns and Maturity" and "EPF Returns and Balance" page at the end.  The idea for this section is to give clients an idea for accumulation of maturity in future if he continue investment till some date in future. In the forcasting section would have three new field called future monthly investment, future interest %,  and future date and a submit button for forecast. when user feed this three field and submit it, it should show user how much his corpus would be for the forecasted date. note - forecasting will take current Total EPF/PPF Corpus and add future forecasted yearwise new contribution plus interest which will be carry forward to next year and so on till future date 