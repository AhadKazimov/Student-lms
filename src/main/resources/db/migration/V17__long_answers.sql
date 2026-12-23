-- TEXT holds 64 KB, less than the 100,000 characters an answer may have.
ALTER TABLE `submissions` MODIFY `text_answer` mediumtext;
