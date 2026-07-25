import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { ApiService } from '../../services/api.service';

@Component({
  selector: 'app-upload',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './upload.component.html',
  styleUrls: ['./upload.component.css']
})
export class UploadComponent {
  isDragging = false;
  isUploading = false;
  errorMessage = '';

  constructor(
    private apiService: ApiService,
    private router: Router
  ) {}

  onDragOver(event: DragEvent) {
    event.preventDefault();
    event.stopPropagation();
    this.isDragging = true;
  }

  onDragLeave(event: DragEvent) {
    event.preventDefault();
    event.stopPropagation();
    this.isDragging = false;
  }

  onDrop(event: DragEvent) {
    event.preventDefault();
    event.stopPropagation();
    this.isDragging = false;
    
    if (event.dataTransfer && event.dataTransfer.files.length > 0) {
      const file = event.dataTransfer.files[0];
      this.processFile(file);
    }
  }

  onFileSelected(event: Event) {
    const input = event.target as HTMLInputElement;
    if (input.files && input.files.length > 0) {
      const file = input.files[0];
      this.processFile(file);
    }
  }

  private processFile(file: File) {
    if (!file.name.toLowerCase().endsWith('.cbl') && !file.name.toLowerCase().endsWith('.cob')) {
      this.errorMessage = 'Invalid file type. Please upload a COBOL file (.cbl or .cob).';
      return;
    }
    
    this.errorMessage = '';
    this.isUploading = true;

    this.apiService.uploadFile(file).subscribe({
      next: (response) => {
        this.isUploading = false;
        this.router.navigate(['/analysis', response.id]);
      },
      error: (err) => {
        this.isUploading = false;
        this.errorMessage = err.error?.error || 'Failed to analyze the COBOL file. Ensure the backend server is running.';
        console.error(err);
      }
    });
  }
}
